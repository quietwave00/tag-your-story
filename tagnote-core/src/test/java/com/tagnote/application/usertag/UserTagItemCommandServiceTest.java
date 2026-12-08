package com.tagnote.application.usertag;

import com.tagnote.application.catalog.detail.model.AlbumDetail;
import com.tagnote.application.catalog.detail.model.TrackDetail;
import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.catalog.selection.AlbumSelectionService;
import com.tagnote.application.catalog.selection.ArtistSelectionService;
import com.tagnote.application.catalog.selection.TrackSelectionService;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.application.usertag.model.SavedCatalogSubject;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserTagItemCommandServiceTest {

    @Mock
    private TrackSelectionService trackSelectionService;
    @Mock
    private AlbumSelectionService albumSelectionService;
    @Mock
    private ArtistSelectionService artistSelectionService;
    @Mock
    private UserTagItemTransactionalWriter writer;

    @InjectMocks
    private UserTagItemCommandService service;

    @Test
    void TRACK_저장은_Track_selection으로_확보한_Catalog_PK로_쓰기를_시작한다() {
        SaveUserTagItemCommand command = command(SavedCatalogSubjectType.TRACK, "spotify-track");
        ImportedTrack track = ImportedTrack.builder()
                .catalogTrackId(10L).spotifyTrackId("spotify-track").artists(List.of()).build();
        UserTagItemSaveResult result = new UserTagItemSaveResult(100L, null, List.of());
        when(trackSelectionService.select("spotify-track")).thenReturn(new TrackDetail(track, List.of()));
        when(writer.save(command, new SavedCatalogSubject(SavedCatalogSubjectType.TRACK, 10L))).thenReturn(result);

        assertThat(service.save(command)).isSameAs(result);
        verify(albumSelectionService, never()).select(any());
    }

    @Test
    void ALBUM_저장은_Album_selection으로_확보한_Catalog_PK로_쓰기를_시작한다() {
        SaveUserTagItemCommand command = command(SavedCatalogSubjectType.ALBUM, "spotify-album");
        ImportedAlbum album = ImportedAlbum.of(20L, "spotify-album", "album", 2026, List.of());
        UserTagItemSaveResult result = new UserTagItemSaveResult(200L, null, List.of());
        when(albumSelectionService.select("spotify-album")).thenReturn(new AlbumDetail(album, List.of()));
        when(writer.save(command, new SavedCatalogSubject(SavedCatalogSubjectType.ALBUM, 20L))).thenReturn(result);

        assertThat(service.save(command)).isSameAs(result);
        verify(trackSelectionService, never()).select(any());
    }

    @Test
    void ARTIST_저장은_시스템_태그_수집_없이_Artist_최소_import로_확보한_Catalog_PK로_쓰기를_시작한다() {
        SaveUserTagItemCommand command = command(SavedCatalogSubjectType.ARTIST, "spotify-artist");
        UserTagItemSaveResult result = new UserTagItemSaveResult(300L, null, List.of());
        when(artistSelectionService.select("spotify-artist")).thenReturn(30L);
        when(writer.save(command, new SavedCatalogSubject(SavedCatalogSubjectType.ARTIST, 30L))).thenReturn(result);

        assertThat(service.save(command)).isSameAs(result);
        verifyNoInteractions(trackSelectionService, albumSelectionService);
    }

    @Test
    void ARTIST_selection이_실패하면_쓰기_트랜잭션을_시작하지_않는다() {
        SaveUserTagItemCommand command = command(SavedCatalogSubjectType.ARTIST, "unavailable");
        when(artistSelectionService.select("unavailable"))
                .thenThrow(new CustomException(ExceptionCode.SPOTIFY_EXCEPTION));

        assertThatThrownBy(() -> service.save(command)).isInstanceOf(CustomException.class);
        verifyNoInteractions(writer);
    }

    @Test
    void selection이_실패하면_쓰기_트랜잭션을_시작하지_않는다() {
        SaveUserTagItemCommand command = command(SavedCatalogSubjectType.TRACK, "unavailable");
        when(trackSelectionService.select("unavailable"))
                .thenThrow(new CustomException(ExceptionCode.SPOTIFY_EXCEPTION));

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(ExceptionCode.SPOTIFY_EXCEPTION);
        verifyNoInteractions(writer);
    }

    @Test
    void 태그를_하나도_지정하지_않은_저장_요청은_만들수없다() {
        assertThatThrownBy(() -> new SaveUserTagItemCommand(
                1L, SavedCatalogSubjectType.TRACK, "spotify-track", null, List.of(), List.of()
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private SaveUserTagItemCommand command(SavedCatalogSubjectType type, String spotifyId) {
        return new SaveUserTagItemCommand(1L, type, spotifyId, "memo", List.of(11L), List.of());
    }
}
