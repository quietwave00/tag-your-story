package com.tagnote.application.usertag;

import com.tagnote.application.usertag.model.CollectionCard;
import com.tagnote.application.usertag.model.CollectionCardPage;
import com.tagnote.application.usertag.model.CollectionDetail;
import com.tagnote.application.usertag.model.CollectionItem;
import com.tagnote.application.usertag.model.CollectionItemPage;
import com.tagnote.application.usertag.model.CollectionOrderType;
import com.tagnote.application.usertag.model.CollectionPreviewItem;
import com.tagnote.application.usertag.model.CollectionSummaries;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.CatalogArtistNameRow;
import com.tagnote.infrastructure.persistence.catalog.TrackArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.CollectionPreviewQuery;
import com.tagnote.infrastructure.persistence.usertag.CollectionPreviewRow;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemTotalRow;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/*
 * 공개 컬렉션 조회(ADR-039). 카탈로그별 공개 태그 카드와 태그 상세를 제공한다. 외부 호출과 Catalog import는 하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionQueryService {

    public static final int PAGE_SIZE = 8;

    private final UserTagRepository userTagRepository;
    private final UserTagItemJpaRepository userTagItemRepository;
    private final CollectionPreviewQuery previewQuery;
    private final TrackJpaRepository trackRepository;
    private final AlbumJpaRepository albumRepository;
    private final ArtistJpaRepository artistRepository;
    private final TrackArtistJpaRepository trackArtistRepository;
    private final AlbumArtistJpaRepository albumArtistRepository;

    /*
     * 기본 정렬(SAVED_AT)의 카탈로그별 공개 컬렉션 목록.
     */
    public CollectionCardPage getCollections(SavedCatalogSubjectType subjectType, String spotifyId, int page) {
        return getCollections(subjectType, spotifyId, CollectionOrderType.SAVED_AT, page);
    }

    /*
     * 카탈로그를 담은 PUBLIC 태그 카드를 반환한다. SAVED_AT은 그 태그에 저장된 시각 desc, LIKE는 태그 좋아요 수 desc이고
     * 동률은 SAVED_AT 순서로 깬다. Catalog에 없는 카탈로그는 빈 결과다.
     */
    public CollectionCardPage getCollections(SavedCatalogSubjectType subjectType, String spotifyId,
                                             CollectionOrderType orderType, int page) {
        Optional<Long> catalogId = findCatalogId(subjectType, spotifyId);
        if (catalogId.isEmpty()) {
            return new CollectionCardPage(List.of(), 0);
        }
        PageRequest pageRequest = PageRequest.of(page, PAGE_SIZE);
        Page<UserTagItemEntity> cards = orderType == CollectionOrderType.LIKE
                ? userTagItemRepository.findCollectionCardsBySubjectOrderByLike(
                        subjectType, catalogId.get(), UserTagVisibility.PUBLIC, pageRequest)
                : userTagItemRepository.findCollectionCardsBySubject(
                        subjectType, catalogId.get(), UserTagVisibility.PUBLIC, pageRequest);
        if (cards.isEmpty()) {
            return new CollectionCardPage(List.of(), cards.getTotalElements());
        }

        CollectionSummaries summaries = summarize(
                cards.stream().map(item -> item.getUserTag().getUserTagId()).distinct().toList()
        );
        List<CollectionCard> result = cards.stream().map(item -> {
            UserTagEntity tag = item.getUserTag();
            return new CollectionCard(
                    tag.getUserTagId(),
                    tag.getName(),
                    tag.getOwner().getDisplayNickname(),
                    summaries.itemCount(tag.getUserTagId()),
                    tag.getVisibleLikeCount(),
                    item.getSavedCatalog().getMemo(),
                    item.getCreatedAt(),
                    summaries.previewItems(tag.getUserTagId())
            );
        }).toList();
        return new CollectionCardPage(result, cards.getTotalElements());
    }

    /*
     * 태그 카드 공통 정보: 태그별 항목 수(1회)와 미리보기(1회)를 태그 수와 무관하게 읽는다.
     */
    public CollectionSummaries summarize(List<Long> userTagIds) {
        if (userTagIds.isEmpty()) {
            return new CollectionSummaries(Map.of(), Map.of());
        }
        Map<Long, Long> itemCounts = userTagItemRepository.countItemsByUserTagIds(userTagIds).stream()
                .collect(Collectors.toMap(UserTagItemTotalRow::userTagId, UserTagItemTotalRow::itemCount));
        Map<Long, List<CollectionPreviewItem>> previews = previewQuery.findPreviews(userTagIds).stream()
                .collect(Collectors.groupingBy(CollectionPreviewRow::userTagId, Collectors.mapping(
                        row -> new CollectionPreviewItem(row.subjectType(), row.spotifyId(), row.title(), row.imageUrl()),
                        Collectors.toList()
                )));
        return new CollectionSummaries(itemCounts, previews);
    }

    /*
     * 카탈로그를 담은 PUBLIC 태그 수. Catalog에 없는 카탈로그는 0이다.
     */
    public long countCollections(SavedCatalogSubjectType subjectType, String spotifyId) {
        return findCatalogId(subjectType, spotifyId)
                .map(catalogId -> userTagItemRepository.countCollectionsBySubject(
                        subjectType, catalogId, UserTagVisibility.PUBLIC
                ))
                .orElse(0L);
    }

    /*
     * 컬렉션 상세. PRIVATE 태그는 소유자만 조회하며, 그 외 조회자(비로그인 포함)에게는 존재를 숨기고 USER_TAG_NOT_FOUND를 반환한다.
     */
    public CollectionItemPage getCollection(Long userTagId, Long viewerId, int page) {
        UserTagEntity tag = userTagRepository.findWithOwnerByUserTagId(userTagId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));
        boolean mine = viewerId != null && tag.isOwnedBy(viewerId);
        if (tag.getVisibility() != UserTagVisibility.PUBLIC && !mine) {
            throw new CustomException(ExceptionCode.USER_TAG_NOT_FOUND);
        }

        Page<UserTagItemEntity> items = userTagItemRepository.findCollectionItems(
                userTagId, PageRequest.of(page, PAGE_SIZE)
        );
        Map<Long, List<String>> trackArtists = artistNames(trackArtistRepository::findArtistNamesByTrackIds,
                items.stream().map(UserTagItemEntity::getSavedCatalog)
                        .filter(saved -> saved.getSubjectType() == SavedCatalogSubjectType.TRACK)
                        .map(SavedCatalogEntity::getSubjectId));
        Map<Long, List<String>> albumArtists = artistNames(albumArtistRepository::findArtistNamesByAlbumIds,
                items.stream().map(UserTagItemEntity::getSavedCatalog)
                        .filter(saved -> saved.getSubjectType() == SavedCatalogSubjectType.ALBUM)
                        .map(SavedCatalogEntity::getSubjectId));

        List<CollectionItem> result = items.stream()
                .map(item -> toCollectionItem(item, trackArtists, albumArtists))
                .toList();
        // 상세의 itemCount와 항목 totalCount는 같은 값이므로 count 쿼리를 한 번만 사용한다.
        long itemCount = items.getTotalElements();
        CollectionDetail detail = new CollectionDetail(tag.getUserTagId(), tag.getName(), tag.getVisibility(),
                tag.getOwner().getDisplayNickname(), itemCount, tag.getVisibleLikeCount(), mine);
        return new CollectionItemPage(detail, result, itemCount);
    }

    private CollectionItem toCollectionItem(UserTagItemEntity item, Map<Long, List<String>> trackArtists,
                                            Map<Long, List<String>> albumArtists) {
        SavedCatalogEntity saved = item.getSavedCatalog();
        return switch (saved.getSubjectType()) {
            case TRACK -> {
                TrackEntity track = saved.getTrack();
                yield new CollectionItem(saved.getSavedCatalogId(), saved.getSubjectType(), track.getSpotifyId(),
                        track.getTitle(), trackArtists.getOrDefault(track.getTrackId(), List.of()),
                        track.getAlbum().getImageUrl(), saved.getMemo(), item.getCreatedAt());
            }
            case ALBUM -> {
                AlbumEntity album = saved.getAlbum();
                yield new CollectionItem(saved.getSavedCatalogId(), saved.getSubjectType(), album.getSpotifyId(),
                        album.getTitle(), albumArtists.getOrDefault(album.getAlbumId(), List.of()),
                        album.getImageUrl(), saved.getMemo(), item.getCreatedAt());
            }
            // Artist 항목: title은 아티스트명, artistNames는 빈 배열, imageUrl은 artist.image_url.
            case ARTIST -> {
                ArtistEntity artist = saved.getArtist();
                yield new CollectionItem(saved.getSavedCatalogId(), saved.getSubjectType(), artist.getSpotifyId(),
                        artist.getName(), List.of(), artist.getImageUrl(), saved.getMemo(), item.getCreatedAt());
            }
        };
    }

    /*
     * 타입별로 1회씩 credit 순서의 아티스트 이름을 일괄 조회한다. 대상이 없으면 쿼리하지 않는다.
     */
    private Map<Long, List<String>> artistNames(
            Function<Set<Long>, List<CatalogArtistNameRow>> query,
            Stream<Long> subjectIds
    ) {
        Set<Long> ids = subjectIds.collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> result = new HashMap<>();
        for (CatalogArtistNameRow row : query.apply(ids)) {
            result.computeIfAbsent(row.subjectId(), ignored -> new ArrayList<>()).add(row.artistName());
        }
        return result;
    }

    private Optional<Long> findCatalogId(SavedCatalogSubjectType subjectType, String spotifyId) {
        return switch (subjectType) {
            case TRACK -> trackRepository.findBySpotifyId(spotifyId).map(TrackEntity::getTrackId);
            case ALBUM -> albumRepository.findBySpotifyId(spotifyId).map(AlbumEntity::getAlbumId);
            case ARTIST -> artistRepository.findBySpotifyId(spotifyId).map(ArtistEntity::getArtistId);
        };
    }
}
