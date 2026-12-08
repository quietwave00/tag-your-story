package com.tagnote.application.usertag;

import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.application.usertag.model.SavedCatalogSubject;
import com.tagnote.application.usertag.model.SavedCatalogView;
import com.tagnote.application.usertag.model.SavedUserTag;
import com.tagnote.application.usertag.model.UpdateUserTagCommand;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import com.tagnote.application.usertag.model.UserTagItemSaveStatus;
import com.tagnote.application.usertag.model.UserTagView;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.domain.usertag.service.UserTagService;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.SavedCatalogJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/*
 * 컬렉션 쓰기 트랜잭션. 같은 사용자의 쓰기는 ActiveUserWriteGuard 잠금으로 직렬화하고,
 * DB unique 제약은 최종 방어선으로 둔다. 외부 API 호출은 이 클래스에서 하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class UserTagItemTransactionalWriter {

    private final ActiveUserWriteGuard activeUserWriteGuard;
    private final UserTagRepository userTagRepository;
    private final UserTagService userTagService;
    private final SavedCatalogJpaRepository savedCatalogRepository;
    private final UserTagItemJpaRepository userTagItemRepository;
    private final TrackJpaRepository trackRepository;
    private final AlbumJpaRepository albumRepository;
    private final ArtistJpaRepository artistRepository;

    /*
     * 지정 태그 소유 검증 → 신규 태그 find-or-create → 저장 카탈로그 find-or-create와 메모 반영 → 없는 연결만 추가.
     */
    @Transactional
    public UserTagItemSaveResult save(SaveUserTagItemCommand command, SavedCatalogSubject subject) {
        UserEntity owner = activeUserWriteGuard.lock(command.userId());
        List<UserTagEntity> requestedTags = getOwnedUserTags(command.userTagIds(), owner.getUserId());
        List<UserTagEntity> newTags = userTagService.makeUserTags(owner, command.newUserTags());
        List<UserTagEntity> targets = distinctById(requestedTags, newTags);

        Optional<SavedCatalogEntity> existing = savedCatalogRepository.findByOwner_UserIdAndSubjectTypeAndSubjectId(
                owner.getUserId(), subject.type(), subject.catalogId()
        );
        SavedCatalogEntity savedCatalog;
        Set<Long> linkedTagIds;
        if (existing.isPresent()) {
            savedCatalog = existing.get();
            if (command.memo() != null) {
                savedCatalog.changeMemo(command.memo());
            }
            linkedTagIds = new HashSet<>(userTagItemRepository.findLinkedUserTagIds(
                    savedCatalog.getSavedCatalogId(),
                    targets.stream().map(UserTagEntity::getUserTagId).toList()
            ));
        } else {
            savedCatalog = savedCatalogRepository.save(createSavedCatalog(owner, subject, command.memo()));
            linkedTagIds = Set.of();
        }

        List<UserTagItemEntity> newItems = new ArrayList<>();
        List<SavedUserTag> results = new ArrayList<>();
        for (UserTagEntity tag : targets) {
            boolean alreadySaved = linkedTagIds.contains(tag.getUserTagId());
            if (!alreadySaved) {
                newItems.add(UserTagItemEntity.of(tag, savedCatalog));
            }
            results.add(new SavedUserTag(
                    tag.getUserTagId(), tag.getName(), tag.getVisibility(),
                    alreadySaved ? UserTagItemSaveStatus.ALREADY_SAVED : UserTagItemSaveStatus.CREATED
            ));
        }
        if (!newItems.isEmpty()) {
            userTagItemRepository.saveAll(newItems);
        }
        return new UserTagItemSaveResult(savedCatalog.getSavedCatalogId(), savedCatalog.getMemo(), results);
    }

    @Transactional
    public UserTagView updateUserTag(UpdateUserTagCommand command) {
        activeUserWriteGuard.lock(command.userId());
        UserTagEntity userTag = getOwnedUserTag(command.userTagId(), command.userId());
        if (command.name() != null && !command.name().equals(userTag.getName())) {
            if (userTagRepository.existsByOwner_UserIdAndNameAndUserTagIdNot(
                    command.userId(), command.name(), userTag.getUserTagId())) {
                throw new CustomException(ExceptionCode.USER_TAG_NAME_DUPLICATED);
            }
            userTag.rename(command.name());
        }
        if (command.visibility() != null) {
            userTag.changeVisibility(command.visibility());
        }
        return new UserTagView(userTag.getUserTagId(), userTag.getName(), userTag.getVisibility());
    }

    @Transactional
    public SavedCatalogView updateMemo(Long userId, Long savedCatalogId, String memo) {
        activeUserWriteGuard.lock(userId);
        SavedCatalogEntity savedCatalog = savedCatalogRepository.findById(savedCatalogId)
                .orElseThrow(() -> new CustomException(ExceptionCode.SAVED_CATALOG_NOT_FOUND));
        if (!savedCatalog.isOwnedBy(userId)) {
            throw new CustomException(ExceptionCode.SAVED_CATALOG_ACCESS_DENIED);
        }
        savedCatalog.changeMemo(memo);
        return new SavedCatalogView(savedCatalog.getSavedCatalogId(), savedCatalog.getMemo());
    }

    /*
     * 태그에서 항목을 제거한다. 마지막 태그였다면 저장 카탈로그와 메모도 같은 트랜잭션에서 삭제한다.
     */
    @Transactional
    public void removeItem(Long userId, Long userTagId, Long savedCatalogId) {
        activeUserWriteGuard.lock(userId);
        getOwnedUserTag(userTagId, userId);
        UserTagItemEntity item = userTagItemRepository.findItem(userTagId, savedCatalogId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_TAG_ITEM_NOT_FOUND));
        long linkCount = userTagItemRepository.countBySavedCatalog_SavedCatalogId(savedCatalogId);
        userTagItemRepository.delete(item);
        if (linkCount <= 1) {
            savedCatalogRepository.delete(item.getSavedCatalog());
        }
    }

    private UserTagEntity getOwnedUserTag(Long userTagId, Long userId) {
        UserTagEntity userTag = userTagRepository.findById(userTagId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));
        if (!userTag.isOwnedBy(userId)) {
            throw new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED);
        }
        return userTag;
    }

    private List<UserTagEntity> getOwnedUserTags(List<Long> userTagIds, Long userId) {
        List<Long> ids = userTagIds.stream().distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, UserTagEntity> byId = userTagRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(UserTagEntity::getUserTagId, Function.identity()));
        if (byId.size() != ids.size()) {
            throw new CustomException(ExceptionCode.USER_TAG_NOT_FOUND);
        }
        if (byId.values().stream().anyMatch(tag -> !tag.isOwnedBy(userId))) {
            throw new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED);
        }
        return ids.stream().map(byId::get).toList();
    }

    private List<UserTagEntity> distinctById(List<UserTagEntity> first, List<UserTagEntity> second) {
        LinkedHashMap<Long, UserTagEntity> byId = new LinkedHashMap<>();
        first.forEach(tag -> byId.putIfAbsent(tag.getUserTagId(), tag));
        second.forEach(tag -> byId.putIfAbsent(tag.getUserTagId(), tag));
        return List.copyOf(byId.values());
    }

    private SavedCatalogEntity createSavedCatalog(UserEntity owner, SavedCatalogSubject subject, String memo) {
        return switch (subject.type()) {
            case TRACK -> {
                TrackEntity track = trackRepository.findById(subject.catalogId())
                        .orElseThrow(() -> new CustomException(ExceptionCode.TRACK_NOT_FOUND));
                yield SavedCatalogEntity.forTrack(owner, track, memo);
            }
            case ALBUM -> {
                AlbumEntity album = albumRepository.findById(subject.catalogId())
                        .orElseThrow(() -> new CustomException(ExceptionCode.ALBUM_NOT_FOUND));
                yield SavedCatalogEntity.forAlbum(owner, album, memo);
            }
            case ARTIST -> {
                ArtistEntity artist = artistRepository.findById(subject.catalogId())
                        .orElseThrow(() -> new CustomException(ExceptionCode.ARTIST_NOT_FOUND));
                yield SavedCatalogEntity.forArtist(owner, artist, memo);
            }
        };
    }
}
