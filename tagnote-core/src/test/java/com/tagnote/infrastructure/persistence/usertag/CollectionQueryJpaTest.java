package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.application.usertag.CollectionQueryService;
import com.tagnote.application.usertag.model.CollectionCard;
import com.tagnote.application.usertag.model.CollectionCardPage;
import com.tagnote.application.usertag.model.CollectionItem;
import com.tagnote.application.usertag.model.CollectionItemPage;
import com.tagnote.application.usertag.model.CollectionPreviewItem;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.UserStatus;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumArtistEntity;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@ContextConfiguration(classes = UserTagCollectionJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class CollectionQueryJpaTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 12, 1, 12, 0);

    @Autowired
    private UserTagRepository userTagRepository;
    @Autowired
    private SavedCatalogJpaRepository savedCatalogRepository;
    @Autowired
    private UserTagItemJpaRepository userTagItemRepository;
    @Autowired
    private TrackJpaRepository trackRepository;
    @Autowired
    private AlbumJpaRepository albumRepository;
    @Autowired
    private ArtistJpaRepository artistRepository;
    @Autowired
    private TrackArtistJpaRepository trackArtistRepository;
    @Autowired
    private AlbumArtistJpaRepository albumArtistRepository;
    @Autowired
    private TestEntityManager entityManager;

    private CollectionPreviewQuery previewQuery;
    private CollectionQueryService queryService;
    private UserEntity owner;

    @BeforeEach
    void setUp() {
        previewQuery = new CollectionPreviewQuery(entityManager.getEntityManager());
        queryService = new CollectionQueryService(userTagRepository, userTagItemRepository, previewQuery,
                trackRepository, albumRepository, artistRepository, trackArtistRepository, albumArtistRepository);
        owner = persistUser("owner");
    }

    @Test
    void 카탈로그별_목록은_PUBLIC_태그만_저장순_desc로_반환하고_동률은_id_desc다() {
        TrackEntity target = persistTrack("cover-target");
        UserEntity other = persistUser("other");
        UserTagEntity oldest = persistTag(owner, "오래된", UserTagVisibility.PUBLIC);
        UserTagEntity secret = persistTag(owner, "비밀", UserTagVisibility.PRIVATE);
        UserTagEntity tieFirst = persistTag(other, "동률1", UserTagVisibility.PUBLIC);
        UserTagEntity tieSecond = persistTag(other, "동률2", UserTagVisibility.PUBLIC);
        SavedCatalogEntity ownerSaved = saveTrack(owner, target, "owner memo");
        SavedCatalogEntity otherSaved = saveTrack(other, target, null);
        link(oldest, ownerSaved, BASE_TIME);
        link(secret, ownerSaved, BASE_TIME.plusHours(5));
        link(tieFirst, otherSaved, BASE_TIME.plusHours(1));
        link(tieSecond, otherSaved, BASE_TIME.plusHours(1));
        entityManager.clear();

        CollectionCardPage result = queryService.getCollections(
                SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 0
        );

        assertThat(result.collections()).extracting(CollectionCard::name)
                .containsExactly("동률2", "동률1", "오래된");
        assertThat(result.totalCount()).isEqualTo(3);
        assertThat(result.collections()).extracting(CollectionCard::savedAt)
                .containsExactly(BASE_TIME.plusHours(1), BASE_TIME.plusHours(1), BASE_TIME);
        assertThat(queryService.countCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId()))
                .isEqualTo(3);
    }

    @Test
    void 카탈로그별_목록은_페이지_크기_8과_totalCount를_지킨다() {
        TrackEntity target = persistTrack(null);
        SavedCatalogEntity saved = saveTrack(owner, target, null);
        for (int i = 0; i < 9; i++) {
            link(persistTag(owner, "tag-" + i, UserTagVisibility.PUBLIC), saved, BASE_TIME.plusMinutes(i));
        }
        entityManager.clear();

        CollectionCardPage first = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 0);
        CollectionCardPage second = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 1);
        CollectionCardPage beyond = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 2);

        assertThat(first.collections()).hasSize(CollectionQueryService.PAGE_SIZE);
        assertThat(first.collections().get(0).name()).isEqualTo("tag-8");
        assertThat(second.collections()).extracting(CollectionCard::name).containsExactly("tag-0");
        assertThat(beyond.collections()).isEmpty();
        assertThat(first.totalCount()).isEqualTo(9);
        assertThat(second.totalCount()).isEqualTo(9);
        assertThat(beyond.totalCount()).isEqualTo(9);
    }

    @Test
    void 카드의_메모는_그_태그_소유자의_메모이고_항목수와_미리보기를_함께_준다() {
        TrackEntity target = persistTrack("https://img/target");
        TrackEntity another = persistTrack("https://img/another");
        UserEntity other = persistUser("other");
        UserTagEntity ownerTag = persistTag(owner, "내 태그", UserTagVisibility.PUBLIC);
        UserTagEntity otherTag = persistTag(other, "남의 태그", UserTagVisibility.PUBLIC);
        link(ownerTag, saveTrack(owner, target, "owner memo"), BASE_TIME);
        link(ownerTag, saveTrack(owner, another, null), BASE_TIME.plusMinutes(1));
        link(otherTag, saveTrack(other, target, "other memo"), BASE_TIME.plusMinutes(2));
        entityManager.clear();

        CollectionCardPage result = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 0);

        CollectionCard otherCard = result.collections().get(0);
        CollectionCard ownerCard = result.collections().get(1);
        assertThat(otherCard.memo()).isEqualTo("other memo");
        assertThat(otherCard.ownerNickname()).isEqualTo("other");
        assertThat(otherCard.itemCount()).isEqualTo(1);
        assertThat(ownerCard.memo()).isEqualTo("owner memo");
        assertThat(ownerCard.itemCount()).isEqualTo(2);
        assertThat(ownerCard.previewItems()).extracting(CollectionPreviewItem::spotifyId)
                .containsExactly(another.getSpotifyId(), target.getSpotifyId());
        assertThat(ownerCard.previewItems()).extracting(CollectionPreviewItem::imageUrl)
                .containsExactly("https://img/another", "https://img/target");
    }

    @Test
    void 미리보기는_태그별_최신_저장순_최대_4개이고_Track은_Album_이미지를_쓴다() {
        UserTagEntity empty = persistTag(owner, "빈 태그", UserTagVisibility.PUBLIC);
        UserTagEntity single = persistTag(owner, "한 개", UserTagVisibility.PUBLIC);
        UserTagEntity five = persistTag(owner, "다섯 개", UserTagVisibility.PUBLIC);
        AlbumEntity savedAlbum = persistAlbum("https://img/album");
        link(single, saveAlbum(owner, savedAlbum), BASE_TIME);
        List<TrackEntity> tracks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TrackEntity track = persistTrack("https://img/track-" + i);
            tracks.add(track);
            link(five, saveTrack(owner, track, null), BASE_TIME.plusMinutes(i));
        }
        entityManager.clear();

        List<CollectionPreviewRow> rows = previewQuery.findPreviews(
                List.of(empty.getUserTagId(), single.getUserTagId(), five.getUserTagId())
        );

        assertThat(rows).filteredOn(row -> row.userTagId().equals(empty.getUserTagId())).isEmpty();
        assertThat(rows).filteredOn(row -> row.userTagId().equals(single.getUserTagId()))
                .extracting(CollectionPreviewRow::subjectType, CollectionPreviewRow::spotifyId,
                        CollectionPreviewRow::imageUrl)
                .containsExactly(tuple(
                        SavedCatalogSubjectType.ALBUM, savedAlbum.getSpotifyId(), "https://img/album"));
        assertThat(rows).filteredOn(row -> row.userTagId().equals(five.getUserTagId()))
                .extracting(CollectionPreviewRow::imageUrl)
                .containsExactly("https://img/track-4", "https://img/track-3", "https://img/track-2",
                        "https://img/track-1");
        assertThat(rows).filteredOn(row -> row.userTagId().equals(five.getUserTagId()))
                .extracting(CollectionPreviewRow::title)
                .containsExactly(tracks.get(4).getTitle(), tracks.get(3).getTitle(), tracks.get(2).getTitle(),
                        tracks.get(1).getTitle());
    }

    @Test
    void 탈퇴한_소유자의_PUBLIC_컬렉션은_공개를_유지하고_탈퇴한_사용자로_표시한다() {
        TrackEntity target = persistTrack(null);
        UserTagEntity tag = persistTag(owner, "남겨진 태그", UserTagVisibility.PUBLIC);
        link(tag, saveTrack(owner, target, "memo"), BASE_TIME);
        owner.withdraw();
        entityManager.flush();
        entityManager.clear();

        CollectionCardPage cards = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 0);
        CollectionItemPage detail = queryService.getCollection(tag.getUserTagId(), null, 0);

        assertThat(cards.collections()).extracting(CollectionCard::ownerNickname).containsExactly("탈퇴한 사용자");
        assertThat(detail.tag().ownerNickname()).isEqualTo("탈퇴한 사용자");
        assertThat(detail.items()).hasSize(1);
    }

    @Test
    void Catalog에_없는_카탈로그는_import하지_않고_빈_결과와_0을_1회_쿼리로_반환한다() {
        long albumCount = albumRepository.count();
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        CollectionCardPage result = queryService.getCollections(SavedCatalogSubjectType.ALBUM, "not-imported", 0);

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        assertThat(result.collections()).isEmpty();
        assertThat(result.totalCount()).isZero();
        assertThat(queryService.countCollections(SavedCatalogSubjectType.TRACK, "not-imported")).isZero();
        assertThat(albumRepository.count()).isEqualTo(albumCount);
    }

    @Test
    void 카탈로그별_목록과_건수는_카드_수에_비례하지_않는_쿼리_수를_쓴다() {
        TrackEntity target = persistTrack("https://img/target");
        for (int i = 0; i < 6; i++) {
            UserEntity user = persistUser("user-" + i);
            UserTagEntity tag = persistTag(user, "tag-" + i, UserTagVisibility.PUBLIC);
            link(tag, saveTrack(user, target, "memo-" + i), BASE_TIME.plusMinutes(i));
            link(tag, saveTrack(user, persistTrack(null), null), BASE_TIME.plusMinutes(10 + i));
        }
        entityManager.clear();
        Statistics statistics = statistics();

        statistics.clear();
        CollectionCardPage result = queryService.getCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId(), 0);
        long listQueries = statistics.getPrepareStatementCount();

        statistics.clear();
        queryService.countCollections(SavedCatalogSubjectType.TRACK, target.getSpotifyId());
        long countQueries = statistics.getPrepareStatementCount();

        assertThat(result.collections()).hasSize(6);
        assertThat(result.collections()).allSatisfy(card -> assertThat(card.previewItems()).hasSize(2));
        assertThat(listQueries).isLessThanOrEqualTo(5L);
        assertThat(countQueries).isLessThanOrEqualTo(2L);
    }

    @Test
    void 상세는_PRIVATE_태그를_소유자에게만_보여주고_타인과_비로그인에게는_NOT_FOUND다() {
        UserEntity other = persistUser("other");
        UserTagEntity secret = persistTag(owner, "비밀", UserTagVisibility.PRIVATE);
        link(secret, saveTrack(owner, persistTrack(null), null), BASE_TIME);
        entityManager.clear();

        CollectionItemPage mine = queryService.getCollection(secret.getUserTagId(), owner.getUserId(), 0);

        assertThat(mine.tag().mine()).isTrue();
        assertThat(mine.tag().visibility()).isEqualTo(UserTagVisibility.PRIVATE);
        assertThat(mine.items()).hasSize(1);
        assertNotFound(() -> queryService.getCollection(secret.getUserTagId(), other.getUserId(), 0));
        assertNotFound(() -> queryService.getCollection(secret.getUserTagId(), null, 0));
        assertNotFound(() -> queryService.getCollection(999_999L, owner.getUserId(), 0));
    }

    @Test
    void 상세는_항목을_저장순_desc로_아티스트와_커버와_메모와_함께_반환하고_쿼리는_6회_이하다() {
        ArtistEntity first = persistArtist("First");
        ArtistEntity second = persistArtist("Second");
        TrackEntity track = persistTrack("https://img/track-album");
        entityManager.persistAndFlush(TrackArtistEntity.create(track, second, 0));
        entityManager.persistAndFlush(TrackArtistEntity.create(track, first, 1));
        AlbumEntity album = persistAlbum(null);
        entityManager.persistAndFlush(AlbumArtistEntity.create(album, first, 0));
        UserTagEntity tag = persistTag(owner, "섞인 태그", UserTagVisibility.PUBLIC);
        SavedCatalogEntity savedTrack = saveTrack(owner, track, "track memo");
        SavedCatalogEntity savedAlbum = saveAlbum(owner, album);
        link(tag, savedTrack, BASE_TIME);
        link(tag, savedAlbum, BASE_TIME.plusMinutes(1));
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        CollectionItemPage result = queryService.getCollection(tag.getUserTagId(), null, 0);

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
        assertThat(result.tag().mine()).isFalse();
        assertThat(result.tag().itemCount()).isEqualTo(2);
        assertThat(result.totalCount()).isEqualTo(2);
        CollectionItem albumItem = result.items().get(0);
        CollectionItem trackItem = result.items().get(1);
        assertThat(albumItem.savedCatalogId()).isEqualTo(savedAlbum.getSavedCatalogId());
        assertThat(albumItem.subjectType()).isEqualTo(SavedCatalogSubjectType.ALBUM);
        assertThat(albumItem.artistNames()).containsExactly("First");
        assertThat(albumItem.imageUrl()).isNull();
        assertThat(albumItem.memo()).isNull();
        assertThat(trackItem.spotifyId()).isEqualTo(track.getSpotifyId());
        assertThat(trackItem.artistNames()).containsExactly("Second", "First");
        assertThat(trackItem.imageUrl()).isEqualTo("https://img/track-album");
        assertThat(trackItem.memo()).isEqualTo("track memo");
        assertThat(trackItem.savedAt()).isEqualTo(BASE_TIME);
    }

    @Test
    void Artist별_목록과_건수는_PUBLIC_태그만_반환하고_미리보기는_아티스트명과_이미지를_쓴다() {
        ArtistEntity artist = persistArtist("Artist", "https://img/artist");
        UserEntity other = persistUser("other");
        UserTagEntity mine = persistTag(owner, "최애", UserTagVisibility.PUBLIC);
        UserTagEntity secret = persistTag(owner, "비밀", UserTagVisibility.PRIVATE);
        UserTagEntity othersTag = persistTag(other, "남의 최애", UserTagVisibility.PUBLIC);
        SavedCatalogEntity ownerSaved = saveArtist(owner, artist, "owner memo");
        link(mine, ownerSaved, BASE_TIME);
        link(secret, ownerSaved, BASE_TIME.plusMinutes(5));
        link(othersTag, saveArtist(other, artist, null), BASE_TIME.plusMinutes(1));
        link(mine, saveTrack(owner, persistTrack("https://img/track"), null), BASE_TIME.plusMinutes(2));
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        CollectionCardPage result = queryService.getCollections(SavedCatalogSubjectType.ARTIST, artist.getSpotifyId(), 0);

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(5L);
        assertThat(result.collections()).extracting(CollectionCard::name).containsExactly("남의 최애", "최애");
        assertThat(result.totalCount()).isEqualTo(2);
        CollectionCard mineCard = result.collections().get(1);
        assertThat(mineCard.memo()).isEqualTo("owner memo");
        assertThat(mineCard.itemCount()).isEqualTo(2);
        assertThat(mineCard.previewItems())
                .extracting(CollectionPreviewItem::subjectType, CollectionPreviewItem::title,
                        CollectionPreviewItem::imageUrl)
                .containsExactly(
                        tuple(SavedCatalogSubjectType.TRACK, mineCard.previewItems().get(0).title(), "https://img/track"),
                        tuple(SavedCatalogSubjectType.ARTIST, "Artist", "https://img/artist"));
        assertThat(mineCard.previewItems().get(1).spotifyId()).isEqualTo(artist.getSpotifyId());
        assertThat(queryService.countCollections(SavedCatalogSubjectType.ARTIST, artist.getSpotifyId()))
                .isEqualTo(2);
    }

    @Test
    void Catalog에_없는_Artist는_import하지_않고_빈_결과와_0을_반환한다() {
        long artistCount = artistRepository.count();
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        CollectionCardPage result = queryService.getCollections(SavedCatalogSubjectType.ARTIST, "not-imported", 0);

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        assertThat(result.collections()).isEmpty();
        assertThat(result.totalCount()).isZero();
        assertThat(queryService.countCollections(SavedCatalogSubjectType.ARTIST, "not-imported")).isZero();
        assertThat(artistRepository.count()).isEqualTo(artistCount);
    }

    @Test
    void 상세의_Artist_항목은_아티스트명과_빈_artistNames와_아티스트_이미지를_주고_쿼리는_6회_이하다() {
        ArtistEntity credited = persistArtist("Credited", null);
        TrackEntity track = persistTrack("https://img/track-album");
        entityManager.persistAndFlush(TrackArtistEntity.create(track, credited, 0));
        AlbumEntity album = persistAlbum("https://img/album");
        entityManager.persistAndFlush(AlbumArtistEntity.create(album, credited, 0));
        ArtistEntity savedArtist = persistArtist("Saved Artist", "https://img/artist");
        UserTagEntity tag = persistTag(owner, "세 종류", UserTagVisibility.PUBLIC);
        link(tag, saveTrack(owner, track, null), BASE_TIME);
        link(tag, saveAlbum(owner, album), BASE_TIME.plusMinutes(1));
        SavedCatalogEntity artistSaved = saveArtist(owner, savedArtist, "artist memo");
        link(tag, artistSaved, BASE_TIME.plusMinutes(2));
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        CollectionItemPage result = queryService.getCollection(tag.getUserTagId(), null, 0);

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
        assertThat(result.items()).extracting(CollectionItem::subjectType).containsExactly(
                SavedCatalogSubjectType.ARTIST, SavedCatalogSubjectType.ALBUM, SavedCatalogSubjectType.TRACK);
        CollectionItem artistItem = result.items().get(0);
        assertThat(artistItem.savedCatalogId()).isEqualTo(artistSaved.getSavedCatalogId());
        assertThat(artistItem.spotifyId()).isEqualTo(savedArtist.getSpotifyId());
        assertThat(artistItem.title()).isEqualTo("Saved Artist");
        assertThat(artistItem.artistNames()).isEmpty();
        assertThat(artistItem.imageUrl()).isEqualTo("https://img/artist");
        assertThat(artistItem.memo()).isEqualTo("artist memo");
        assertThat(result.items().get(1).artistNames()).containsExactly("Credited");
        assertThat(result.items().get(2).artistNames()).containsExactly("Credited");
        assertThat(result.items().get(2).imageUrl()).isEqualTo("https://img/track-album");
    }

    @Test
    void 이미지가_없는_Artist_항목은_imageUrl이_null이다() {
        ArtistEntity artist = persistArtist("No Image", null);
        UserTagEntity tag = persistTag(owner, "이미지 없음", UserTagVisibility.PUBLIC);
        link(tag, saveArtist(owner, artist, null), BASE_TIME);
        entityManager.clear();

        CollectionItemPage detail = queryService.getCollection(tag.getUserTagId(), null, 0);
        List<CollectionPreviewRow> previews = previewQuery.findPreviews(List.of(tag.getUserTagId()));

        assertThat(detail.items()).extracting(CollectionItem::imageUrl).containsExactly((String) null);
        assertThat(previews).extracting(CollectionPreviewRow::title, CollectionPreviewRow::imageUrl)
                .containsExactly(tuple("No Image", null));
    }

    private void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(ExceptionCode.USER_TAG_NOT_FOUND);
    }

    private Statistics statistics() {
        return entityManager.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
    }

    private UserEntity persistUser(String userKey) {
        return entityManager.persistAndFlush(UserEntity.builder()
                .userKey(userKey)
                .email(userKey + "@test.com")
                .nickname(userKey)
                .role(Role.ROLE_USER)
                .userStatus(UserStatus.ACTIVE)
                .build());
    }

    private UserTagEntity persistTag(UserEntity tagOwner, String name, UserTagVisibility visibility) {
        return userTagRepository.saveAndFlush(UserTagEntity.create(tagOwner, name, visibility));
    }

    private ArtistEntity persistArtist(String name) {
        return persistArtist(name, null);
    }

    private ArtistEntity persistArtist(String name, String imageUrl) {
        return entityManager.persistAndFlush(ArtistEntity.create(name, "artist-" + UUID.randomUUID(), imageUrl));
    }

    private AlbumEntity persistAlbum(String imageUrl) {
        String suffix = UUID.randomUUID().toString();
        return entityManager.persistAndFlush(AlbumEntity.create("album-" + suffix, "album-" + suffix, 2026, imageUrl));
    }

    private TrackEntity persistTrack(String albumImageUrl) {
        String suffix = UUID.randomUUID().toString();
        return entityManager.persistAndFlush(TrackEntity.create(
                "track-" + suffix, "track-" + suffix, null, 1000, persistAlbum(albumImageUrl)
        ));
    }

    private SavedCatalogEntity saveTrack(UserEntity savedOwner, TrackEntity track, String memo) {
        return savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forTrack(savedOwner, track, memo));
    }

    private SavedCatalogEntity saveAlbum(UserEntity savedOwner, AlbumEntity album) {
        return savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forAlbum(savedOwner, album, null));
    }

    private SavedCatalogEntity saveArtist(UserEntity savedOwner, ArtistEntity artist, String memo) {
        return savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forArtist(savedOwner, artist, memo));
    }

    /*
     * 저장 시각을 고정하기 위해 @PrePersist가 채운 created_at을 지정한 값으로 바꾼다.
     */
    private void link(UserTagEntity tag, SavedCatalogEntity saved, LocalDateTime savedAt) {
        UserTagItemEntity item = userTagItemRepository.saveAndFlush(UserTagItemEntity.of(tag, saved));
        entityManager.getEntityManager()
                .createNativeQuery("update user_tag_item set created_at = :createdAt where user_tag_item_id = :id")
                .setParameter("createdAt", savedAt)
                .setParameter("id", item.getUserTagItemId())
                .executeUpdate();
    }
}
