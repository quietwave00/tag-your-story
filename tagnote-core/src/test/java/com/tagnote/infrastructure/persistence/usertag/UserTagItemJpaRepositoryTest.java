package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.application.usertag.UserTagQueryService;
import com.tagnote.application.usertag.model.MyUserTag;
import com.tagnote.application.usertag.model.MyUserTags;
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
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import jakarta.persistence.PersistenceException;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ContextConfiguration(classes = UserTagCollectionJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class UserTagItemJpaRepositoryTest {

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
    private TestEntityManager entityManager;

    private UserTagQueryService queryService;
    private UserEntity owner;

    @BeforeEach
    void setUp() {
        queryService = new UserTagQueryService(
                userTagRepository, savedCatalogRepository, userTagItemRepository, trackRepository, albumRepository,
                artistRepository
        );
        owner = persistUser("owner");
    }

    @Test
    void 같은_태그와_저장_카탈로그_연결_unique가_중복을_거부한다() {
        UserTagEntity tag = userTagRepository.saveAndFlush(UserTagEntity.create(owner, "출근길"));
        SavedCatalogEntity saved = savedCatalogRepository.saveAndFlush(
                SavedCatalogEntity.forTrack(owner, persistTrack(), null)
        );
        userTagItemRepository.saveAndFlush(UserTagItemEntity.of(tag, saved));

        assertThatThrownBy(() -> userTagItemRepository.saveAndFlush(UserTagItemEntity.of(tag, saved)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void DB는_존재하지_않는_저장_카탈로그_FK를_거부한다() {
        UserTagEntity tag = userTagRepository.saveAndFlush(UserTagEntity.create(owner, "출근길"));

        assertThatThrownBy(() -> entityManager.getEntityManager().createNativeQuery("""
                insert into user_tag_item (user_tag_id, saved_catalog_id, created_at)
                values (:userTagId, 999999, current_timestamp)
                """)
                .setParameter("userTagId", tag.getUserTagId())
                .executeUpdate()).isInstanceOf(PersistenceException.class);
    }

    @Test
    void visibility를_넣지_않은_user_tag_row는_PUBLIC_기본값을_받는다() {
        entityManager.getEntityManager().createNativeQuery("""
                insert into user_tag (user_id, name, created_at, updated_at)
                values (:userId, 'legacy', current_timestamp, current_timestamp)
                """)
                .setParameter("userId", owner.getUserId())
                .executeUpdate();
        entityManager.clear();

        assertThat(userTagRepository.findAllByOwner_UserIdAndNameIn(owner.getUserId(), List.of("legacy")))
                .extracting(UserTagEntity::getVisibility)
                .containsExactly(UserTagVisibility.PUBLIC);
    }

    @Test
    void 내_태그_목록은_비공개를_포함하고_태그별_항목수와_대상_저장여부를_반환한다() {
        UserTagEntity commute = userTagRepository.save(UserTagEntity.create(owner, "출근길"));
        UserTagEntity secret = userTagRepository.save(UserTagEntity.create(owner, "비밀", UserTagVisibility.PRIVATE));
        UserTagEntity empty = userTagRepository.save(UserTagEntity.create(owner, "빈 태그"));
        UserEntity other = persistUser("other");
        UserTagEntity othersTag = userTagRepository.save(UserTagEntity.create(other, "출근길"));
        TrackEntity target = persistTrack();
        TrackEntity another = persistTrack();
        SavedCatalogEntity savedTarget = savedCatalogRepository.save(SavedCatalogEntity.forTrack(owner, target, "메모"));
        SavedCatalogEntity savedAnother = savedCatalogRepository.save(SavedCatalogEntity.forTrack(owner, another, null));
        SavedCatalogEntity othersSaved = savedCatalogRepository.save(SavedCatalogEntity.forTrack(other, target, null));
        userTagItemRepository.saveAll(List.of(
                UserTagItemEntity.of(commute, savedTarget),
                UserTagItemEntity.of(secret, savedTarget),
                UserTagItemEntity.of(commute, savedAnother),
                UserTagItemEntity.of(othersTag, othersSaved)
        ));
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        MyUserTags result = queryService.getMyUserTags(owner.getUserId(), SavedCatalogSubjectType.TRACK,
                target.getSpotifyId());

        assertThat(result.userTags()).extracting(MyUserTag::name).containsExactly("빈 태그", "비밀", "출근길");
        assertThat(result.userTags()).extracting(MyUserTag::itemCount).containsExactly(0L, 1L, 2L);
        assertThat(result.userTags()).extracting(MyUserTag::saved).containsExactly(false, true, true);
        assertThat(result.userTags()).extracting(MyUserTag::visibility).containsExactly(
                UserTagVisibility.PUBLIC, UserTagVisibility.PRIVATE, UserTagVisibility.PUBLIC
        );
        assertThat(result.savedCatalog().savedCatalogId()).isEqualTo(savedTarget.getSavedCatalogId());
        assertThat(result.savedCatalog().memo()).isEqualTo("메모");
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(4L);
        assertThat(empty.getUserTagId()).isNotNull();
    }

    @Test
    void 대상_없이_조회하면_saved와_savedCatalog가_없고_쿼리는_1회다() {
        userTagRepository.save(UserTagEntity.create(owner, "출근길"));
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = statistics();
        statistics.clear();

        MyUserTags result = queryService.getMyUserTags(owner.getUserId(), null, null);

        assertThat(result.userTags()).extracting(MyUserTag::saved).containsExactly((Boolean) null);
        assertThat(result.savedCatalog()).isNull();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
    }

    @Test
    void Catalog에_없는_대상이면_import하지_않고_saved를_모두_false로_반환한다() {
        userTagRepository.save(UserTagEntity.create(owner, "출근길"));
        entityManager.flush();
        long albumCount = albumRepository.count();

        MyUserTags result = queryService.getMyUserTags(owner.getUserId(), SavedCatalogSubjectType.ALBUM,
                "not-imported");

        assertThat(result.userTags()).extracting(MyUserTag::saved).containsExactly(false);
        assertThat(result.savedCatalog()).isNull();
        assertThat(albumRepository.count()).isEqualTo(albumCount);
    }

    @Test
    void ARTIST_대상이면_Artist_저장여부와_메모를_반환하고_Catalog에_없는_Artist는_import하지_않는다() {
        UserTagEntity favorite = userTagRepository.save(UserTagEntity.create(owner, "최애"));
        UserTagEntity other = userTagRepository.save(UserTagEntity.create(owner, "기타"));
        ArtistEntity artist = entityManager.persistAndFlush(
                ArtistEntity.create("artist", "artist-" + UUID.randomUUID()));
        SavedCatalogEntity saved = savedCatalogRepository.save(SavedCatalogEntity.forArtist(owner, artist, "아티스트 메모"));
        userTagItemRepository.save(UserTagItemEntity.of(favorite, saved));
        entityManager.flush();
        entityManager.clear();
        long artistCount = artistRepository.count();

        MyUserTags result = queryService.getMyUserTags(owner.getUserId(), SavedCatalogSubjectType.ARTIST,
                artist.getSpotifyId());
        MyUserTags notImported = queryService.getMyUserTags(owner.getUserId(), SavedCatalogSubjectType.ARTIST,
                "not-imported");

        assertThat(result.userTags()).extracting(MyUserTag::name).containsExactly("기타", "최애");
        assertThat(result.userTags()).extracting(MyUserTag::saved).containsExactly(false, true);
        assertThat(result.savedCatalog().memo()).isEqualTo("아티스트 메모");
        assertThat(notImported.userTags()).extracting(MyUserTag::saved).containsOnly(false);
        assertThat(notImported.savedCatalog()).isNull();
        assertThat(artistRepository.count()).isEqualTo(artistCount);
        assertThat(other.getUserTagId()).isNotNull();
    }

    @Test
    void subjectType과_spotifyId중_하나만_주면_INVALID_SAVED_CATALOG_SUBJECT다() {
        assertThatThrownBy(() -> queryService.getMyUserTags(owner.getUserId(), SavedCatalogSubjectType.TRACK, null))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(ExceptionCode.INVALID_SAVED_CATALOG_SUBJECT);
        assertThatThrownBy(() -> queryService.getMyUserTags(owner.getUserId(), null, "spotify-track"))
                .isInstanceOf(CustomException.class);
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

    private TrackEntity persistTrack() {
        String suffix = UUID.randomUUID().toString();
        AlbumEntity album = entityManager.persistAndFlush(AlbumEntity.create("album-" + suffix, "album-" + suffix, 2026));
        return entityManager.persistAndFlush(TrackEntity.create(
                "track-" + suffix, "track-" + suffix, null, 1000, album
        ));
    }
}
