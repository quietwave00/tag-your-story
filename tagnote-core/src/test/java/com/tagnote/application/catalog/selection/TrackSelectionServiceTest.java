package com.tagnote.application.catalog.selection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import java.util.Optional;
import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.TrackImportService;
import com.tagnote.application.catalog.detail.model.TrackDetail;
import com.tagnote.application.catalog.detail.TrackDetailReadService;
import com.tagnote.application.enrichment.TagCollectionService;
import com.tagnote.application.catalog.detail.TagPreviewService;
import com.tagnote.application.catalog.detail.CatalogDetailService;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackSelectionServiceTest {
    @Mock private TrackImportService importer;
    @Mock private TagCollectionService collection;
    @Mock private TrackDetailReadService details;
    @Mock private TagPreviewService previews;
    @Mock private CatalogDetailService catalog;

    @Test
    void 수집_상태를_확인한_뒤_저장된_결과를_반환한다() {
        ImportedTrack subject = importedTrack();
        TrackDetail saved = new TrackDetail(subject, List.of());
        when(importer.importTrack("id")).thenReturn(subject);
        when(collection.collect(subject)).thenReturn(subject);
        when(details.findResolved(subject)).thenReturn(Optional.of(saved));
        TrackSelectionService service = new TrackSelectionService(importer, collection, details, previews, catalog);
        assertThat(service.select("id")).isSameAs(saved);
        verify(collection).collect(subject);
    }

    private ImportedTrack importedTrack() {
        return ImportedTrack.of(
                10L,
                "track-1",
                null,
                "Track",
                "ISRC",
                180_000,
                List.of(),
                ImportedAlbum.of(20L, "album-1", "Album", 2026, List.of())
        );
    }
}
