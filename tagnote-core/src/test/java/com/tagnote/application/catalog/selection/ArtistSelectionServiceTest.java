package com.tagnote.application.catalog.selection;

import com.tagnote.application.catalog.detail.CatalogDetailService;
import com.tagnote.application.catalog.detail.model.SpotifyArtistDetail;
import com.tagnote.application.catalog.importer.CatalogArtistWriteService;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateException;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateTarget;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtistSelectionServiceTest {

    private static final String SPOTIFY_ID = "spotify-artist";
    private static final String IMAGE = "https://img/artist";

    @Mock
    private ArtistJpaRepository artists;
    @Mock
    private CatalogDetailService catalogDetails;
    @Mock
    private CatalogArtistWriteService writer;

    @InjectMocks
    private ArtistSelectionService service;

    @Test
    void 없는_Artist는_Spotify를_1회_조회한_뒤_이름과_이미지로_생성한다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.empty());
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail(IMAGE));
        when(writer.create(SPOTIFY_ID, "Artist", IMAGE)).thenReturn(7L);

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(7L);

        verify(catalogDetails, times(1)).getArtist(SPOTIFY_ID);
        verify(writer, never()).fillImageUrlIfMissing(anyLong(), any());
    }

    @Test
    void 이미지가_있는_기존_Artist는_Spotify를_호출하지_않고_쓰기도_하지_않는다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.of(artist(5L, IMAGE)));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(5L);

        verifyNoInteractions(catalogDetails, writer);
    }

    @Test
    void 이미지가_없는_기존_Artist는_Spotify를_1회_조회해_비어_있는_이미지만_채운다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.of(artist(5L, null)));
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail(IMAGE));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(5L);

        verify(catalogDetails, times(1)).getArtist(SPOTIFY_ID);
        verify(writer).fillImageUrlIfMissing(5L, IMAGE);
        verify(writer, never()).create(any(), any(), any());
    }

    @Test
    void 기존_Artist의_Spotify에도_이미지가_없으면_쓰기를_하지_않는다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.of(artist(5L, null)));
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail("NO_IMAGE"));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(5L);

        verifyNoInteractions(writer);
    }

    @Test
    void 기존_Artist의_이미지_조회가_실패하면_이미지_없이_기존_Artist로_저장을_계속한다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.of(artist(5L, null)));
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenThrow(new CustomException(ExceptionCode.SPOTIFY_EXCEPTION));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(5L);

        verifyNoInteractions(writer);
    }

    @Test
    void 없는_Artist의_Spotify_조회가_실패하면_DB를_바꾸지_않고_오류를_전파한다() {
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.empty());
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenThrow(new CustomException(ExceptionCode.SPOTIFY_EXCEPTION));

        assertThatThrownBy(() -> service.select(SPOTIFY_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(ExceptionCode.SPOTIFY_EXCEPTION);
        verifyNoInteractions(writer);
    }

    @Test
    void 생성_경합이면_canonical_Artist를_재조회해_반환하고_비어_있는_이미지를_채운다() {
        when(artists.findBySpotifyId(SPOTIFY_ID))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(artist(9L, null)));
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail(IMAGE));
        when(writer.create(SPOTIFY_ID, "Artist", IMAGE)).thenThrow(duplicate(CatalogDuplicateTarget.ARTIST));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(9L);

        verify(catalogDetails, times(1)).getArtist(SPOTIFY_ID);
        verify(writer, times(1)).create(any(), any(), any());
        verify(writer).fillImageUrlIfMissing(9L, IMAGE);
    }

    @Test
    void 생성_경합의_canonical_Artist에_이미지가_있으면_채우지_않는다() {
        when(artists.findBySpotifyId(SPOTIFY_ID))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(artist(9L, "https://img/other")));
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail(IMAGE));
        when(writer.create(SPOTIFY_ID, "Artist", IMAGE)).thenThrow(duplicate(CatalogDuplicateTarget.ARTIST));

        assertThat(service.select(SPOTIFY_ID)).isEqualTo(9L);

        verify(writer, never()).fillImageUrlIfMissing(anyLong(), any());
    }

    @Test
    void 생성_경합_뒤에도_Artist가_없으면_충돌을_전파한다() {
        CatalogDuplicateException conflict = duplicate(CatalogDuplicateTarget.ARTIST);
        when(artists.findBySpotifyId(SPOTIFY_ID)).thenReturn(Optional.empty());
        when(catalogDetails.getArtist(SPOTIFY_ID)).thenReturn(detail(IMAGE));
        when(writer.create(SPOTIFY_ID, "Artist", IMAGE)).thenThrow(conflict);

        assertThatThrownBy(() -> service.select(SPOTIFY_ID)).isSameAs(conflict);
    }

    private SpotifyArtistDetail detail(String imageUrl) {
        return new SpotifyArtistDetail(SPOTIFY_ID, "Artist", imageUrl, List.of());
    }

    private ArtistEntity artist(long artistId, String imageUrl) {
        ArtistEntity artist = ArtistEntity.create("Artist", SPOTIFY_ID, imageUrl);
        ReflectionTestUtils.setField(artist, "artistId", artistId);
        return artist;
    }

    private CatalogDuplicateException duplicate(CatalogDuplicateTarget target) {
        return new CatalogDuplicateException(target, new RuntimeException("duplicate"));
    }
}
