package com.tagnote.domain.usertag;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SavedCatalogEntityTest {

    private final UserEntity owner = UserEntity.builder().userId(1L).build();

    @Test
    void Track_저장_카탈로그는_subject_type과_subject_id를_Track_PK에_맞춘다() {
        TrackEntity track = track(10L);

        SavedCatalogEntity saved = SavedCatalogEntity.forTrack(owner, track, "메모");

        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.TRACK);
        assertThat(saved.getSubjectId()).isEqualTo(10L);
        assertThat(saved.getTrack()).isSameAs(track);
        assertThat(saved.getAlbum()).isNull();
        assertThat(saved.getMemo()).isEqualTo("메모");
        assertThat(saved.isOwnedBy(1L)).isTrue();
        assertThat(saved.isOwnedBy(2L)).isFalse();
    }

    @Test
    void Album_저장_카탈로그는_subject_type과_subject_id를_Album_PK에_맞춘다() {
        AlbumEntity album = mock(AlbumEntity.class);
        when(album.getAlbumId()).thenReturn(20L);

        SavedCatalogEntity saved = SavedCatalogEntity.forAlbum(owner, album, null);

        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.ALBUM);
        assertThat(saved.getSubjectId()).isEqualTo(20L);
        assertThat(saved.getAlbum()).isSameAs(album);
        assertThat(saved.getTrack()).isNull();
        assertThat(saved.getMemo()).isNull();
    }

    @Test
    void Artist_저장_카탈로그는_subject_type과_subject_id를_Artist_PK에_맞춘다() {
        ArtistEntity artist = mock(ArtistEntity.class);
        when(artist.getArtistId()).thenReturn(30L);

        SavedCatalogEntity saved = SavedCatalogEntity.forArtist(owner, artist, "아티스트 메모");

        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.ARTIST);
        assertThat(saved.getSubjectId()).isEqualTo(30L);
        assertThat(saved.getArtist()).isSameAs(artist);
        assertThat(saved.getTrack()).isNull();
        assertThat(saved.getAlbum()).isNull();
        assertThat(saved.getMemo()).isEqualTo("아티스트 메모");
    }

    @Test
    void PK가_없는_Catalog로는_저장_카탈로그를_만들지_않는다() {
        assertThatThrownBy(() -> SavedCatalogEntity.forTrack(owner, track(null), null))
                .isInstanceOf(NullPointerException.class);
        // 영속화 전 Artist는 PK가 null이다(Mockito mock은 Long getter에 0L을 돌려주므로 실제 객체를 쓴다).
        assertThatThrownBy(() -> SavedCatalogEntity.forArtist(owner, ArtistEntity.create("artist", "spotify-artist"), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SavedCatalogEntity.forArtist(owner, null, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void 빈_문자열_메모는_null로_저장하고_그외_입력은_변형하지_않는다() {
        SavedCatalogEntity saved = SavedCatalogEntity.forTrack(owner, track(10L), "");
        assertThat(saved.getMemo()).isNull();

        saved.changeMemo("  앞뒤 공백 유지  ");
        assertThat(saved.getMemo()).isEqualTo("  앞뒤 공백 유지  ");

        saved.changeMemo(null);
        assertThat(saved.getMemo()).isNull();
    }

    @Test
    void 메모는_500자까지_허용하고_초과하면_거부한다() {
        SavedCatalogEntity saved = SavedCatalogEntity.forTrack(owner, track(10L), "a".repeat(500));
        assertThat(saved.getMemo()).hasSize(500);

        assertThatThrownBy(() -> saved.changeMemo("a".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SavedCatalogEntity.forTrack(owner, track(10L), "a".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(saved.getMemo()).hasSize(500);
    }

    private TrackEntity track(Long trackId) {
        TrackEntity track = mock(TrackEntity.class);
        when(track.getTrackId()).thenReturn(trackId);
        return track;
    }
}
