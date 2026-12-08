package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.UserStatus;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ContextConfiguration(classes = UserTagCollectionJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SavedCatalogJpaRepositoryTest {

    @Autowired
    private SavedCatalogJpaRepository savedCatalogRepository;

    @Autowired
    private TestEntityManager entityManager;

    private UserEntity owner;
    private TrackEntity track;
    private AlbumEntity album;
    private ArtistEntity artist;

    @BeforeEach
    void setUp() {
        owner = persistUser("owner");
        album = entityManager.persistAndFlush(AlbumEntity.create("album", "album-" + UUID.randomUUID(), 2026));
        track = entityManager.persistAndFlush(TrackEntity.create(
                "track", "track-" + UUID.randomUUID(), null, 1000, album
        ));
        artist = entityManager.persistAndFlush(ArtistEntity.create("artist", "artist-" + UUID.randomUUID()));
    }

    @Test
    void 같은_사용자가_같은_카탈로그를_두번_저장하면_unique가_거부한다() {
        savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forTrack(owner, track, "first"));

        assertThatThrownBy(() -> savedCatalogRepository.saveAndFlush(
                SavedCatalogEntity.forTrack(owner, track, "second")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 다른_사용자는_같은_카탈로그를_각자_저장하고_같은_사용자는_Track과_Album을_따로_저장한다() {
        UserEntity other = persistUser("other");

        savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forTrack(owner, track, null));
        savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forTrack(other, track, null));
        savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forAlbum(owner, album, null));

        assertThat(savedCatalogRepository.count()).isEqualTo(3L);
        assertThat(savedCatalogRepository.findByOwner_UserIdAndSubjectTypeAndSubjectId(
                owner.getUserId(), SavedCatalogSubjectType.ALBUM, album.getAlbumId()
        )).get().extracting(SavedCatalogEntity::getAlbum).isEqualTo(album);
    }

    @Test
    void DB_check는_subject_id가_Track_FK와_다르면_거부한다() {
        assertThatThrownBy(() -> insert("TRACK", track.getTrackId() + 1000, track.getTrackId(), null, null))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void DB_check는_Track과_Album_FK가_둘다_있으면_거부한다() {
        assertThatThrownBy(() -> insert("TRACK", track.getTrackId(), track.getTrackId(), album.getAlbumId(), null))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void DB_check는_subject_type과_다른_FK만_있으면_거부한다() {
        assertThatThrownBy(() -> insert("ALBUM", track.getTrackId(), track.getTrackId(), null, null))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void Artist를_저장하고_같은_사용자의_같은_Artist는_unique가_거부한다() {
        SavedCatalogEntity saved = savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forArtist(owner, artist, "memo"));

        assertThat(savedCatalogRepository.findByOwner_UserIdAndSubjectTypeAndSubjectId(
                owner.getUserId(), SavedCatalogSubjectType.ARTIST, artist.getArtistId()
        )).get().extracting(SavedCatalogEntity::getSavedCatalogId).isEqualTo(saved.getSavedCatalogId());
        assertThatThrownBy(() -> savedCatalogRepository.saveAndFlush(
                SavedCatalogEntity.forArtist(owner, artist, null)
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void DB_check는_Artist_FK가_있는_올바른_ARTIST_행을_허용한다() {
        assertThat(insert("ARTIST", artist.getArtistId(), null, null, artist.getArtistId())).isEqualTo(1);
    }

    @Test
    void DB_check는_Artist와_Track_FK가_둘다_있으면_거부한다() {
        assertThatThrownBy(() -> insert("ARTIST", artist.getArtistId(), track.getTrackId(), null, artist.getArtistId()))
                .isInstanceOf(PersistenceException.class);
        assertThatThrownBy(() -> insert("TRACK", track.getTrackId(), track.getTrackId(), null, artist.getArtistId()))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void DB_check는_subject_id가_Artist_FK와_다르면_거부한다() {
        assertThatThrownBy(() -> insert("ARTIST", artist.getArtistId() + 1000, null, null, artist.getArtistId()))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void DB_check는_ARTIST인데_Artist_FK가_없으면_거부한다() {
        assertThatThrownBy(() -> insert("ARTIST", album.getAlbumId(), null, album.getAlbumId(), null))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void DB는_존재하지_않는_사용자_FK를_거부한다() {
        assertThatThrownBy(() -> entityManager.getEntityManager().createNativeQuery("""
                insert into saved_catalog
                    (user_id, subject_type, subject_id, track_id, album_id, created_at, updated_at)
                values
                    (999999, 'TRACK', :trackId, :trackId, null, current_timestamp, current_timestamp)
                """)
                .setParameter("trackId", track.getTrackId())
                .executeUpdate()).isInstanceOf(PersistenceException.class);
    }

    private int insert(String subjectType, Long subjectId, Long trackId, Long albumId, Long artistId) {
        // nullable FK는 null 파라미터 타입 추론을 피하려고 SQL literal로 넣는다(테스트 고정 Long 값만 사용).
        return entityManager.getEntityManager().createNativeQuery("""
                insert into saved_catalog
                    (user_id, subject_type, subject_id, track_id, album_id, artist_id, created_at, updated_at)
                values
                    (:userId, :subjectType, :subjectId, %s, %s, %s, current_timestamp, current_timestamp)
                """.formatted(trackId, albumId, artistId))
                .setParameter("userId", owner.getUserId())
                .setParameter("subjectType", subjectType)
                .setParameter("subjectId", subjectId)
                .executeUpdate();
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
}
