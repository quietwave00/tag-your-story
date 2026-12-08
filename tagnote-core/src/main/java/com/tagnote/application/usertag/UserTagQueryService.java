package com.tagnote.application.usertag;

import com.tagnote.application.usertag.model.MyUserTag;
import com.tagnote.application.usertag.model.MyUserTags;
import com.tagnote.application.usertag.model.SavedCatalogView;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.SavedCatalogJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemCountRow;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserTagQueryService {

    private final UserTagRepository userTagRepository;
    private final SavedCatalogJpaRepository savedCatalogRepository;
    private final UserTagItemJpaRepository userTagItemRepository;
    private final TrackJpaRepository trackRepository;
    private final AlbumJpaRepository albumRepository;
    private final ArtistJpaRepository artistRepository;

    /*
     * 내 태그 전체(비공개 포함)와 태그별 항목 수. 대상 카탈로그가 주어지면 태그별 저장 여부와 현재 메모를 함께 반환한다.
     * 대상 조회는 Catalog에 이미 있는 카탈로그만 사용하며 import하지 않는다.
     */
    public MyUserTags getMyUserTags(Long userId, SavedCatalogSubjectType subjectType, String spotifyId) {
        boolean hasType = subjectType != null;
        boolean hasSpotifyId = StringUtils.hasText(spotifyId);
        if (hasType != hasSpotifyId) {
            throw new CustomException(ExceptionCode.INVALID_SAVED_CATALOG_SUBJECT);
        }

        List<UserTagItemCountRow> rows = userTagRepository.findItemCountsByOwner(userId);
        if (!hasType) {
            return new MyUserTags(rows.stream().map(row -> toMyUserTag(row, null)).toList(), null);
        }

        Optional<SavedCatalogEntity> savedCatalog = findCatalogId(subjectType, spotifyId)
                .flatMap(catalogId -> savedCatalogRepository.findByOwner_UserIdAndSubjectTypeAndSubjectId(
                        userId, subjectType, catalogId
                ));
        Set<Long> savedTagIds = new HashSet<>();
        savedCatalog.ifPresent(saved -> savedTagIds.addAll(
                userTagItemRepository.findUserTagIdsBySavedCatalogId(saved.getSavedCatalogId())
        ));
        SavedCatalogView savedCatalogView = savedCatalog
                .map(saved -> new SavedCatalogView(saved.getSavedCatalogId(), saved.getMemo()))
                .orElse(null);
        return new MyUserTags(
                rows.stream().map(row -> toMyUserTag(row, savedTagIds.contains(row.userTagId()))).toList(),
                savedCatalogView
        );
    }

    private Optional<Long> findCatalogId(SavedCatalogSubjectType subjectType, String spotifyId) {
        return switch (subjectType) {
            case TRACK -> trackRepository.findBySpotifyId(spotifyId).map(TrackEntity::getTrackId);
            case ALBUM -> albumRepository.findBySpotifyId(spotifyId).map(AlbumEntity::getAlbumId);
            case ARTIST -> artistRepository.findBySpotifyId(spotifyId).map(ArtistEntity::getArtistId);
        };
    }

    private MyUserTag toMyUserTag(UserTagItemCountRow row, Boolean saved) {
        return new MyUserTag(row.userTagId(), row.name(), row.visibility(), row.itemCount(), saved);
    }
}
