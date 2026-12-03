package com.tagnote.application.catalog.selection;

import com.tagnote.application.catalog.detail.TrackDetailReadService;
import com.tagnote.application.catalog.detail.CatalogDetailService;
import com.tagnote.application.catalog.detail.TagPreviewService;
import com.tagnote.application.catalog.detail.model.TrackDetail;
import com.tagnote.application.catalog.importer.TrackImportService;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.enrichment.diagnostics.EnrichmentDiagnostics;
import com.tagnote.application.enrichment.TagCollectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TrackSelectionService {

    private final TrackImportService importer;
    private final TagCollectionService collection;
    private final TrackDetailReadService details;
    private final TagPreviewService previews;
    private final CatalogDetailService catalogDetails;

    public TrackDetail select(String spotifyTrackId) {
        try (EnrichmentDiagnostics.Scope ignored = EnrichmentDiagnostics.open("IMPORT_PIPELINE", "TRACK")) {
            ImportedTrack track = importer.importTrack(spotifyTrackId);
            EnrichmentDiagnostics.started(track);
            EnrichmentDiagnostics.release(track.getAlbum(), catalogDetails);
            ImportedTrack identified = collection.collect(track);
            return details.findResolved(identified).orElseGet(() -> new TrackDetail(identified, List.of())
                    .withPreview(previews.fromPersisted(track.getCatalogTrackId(), track.getAlbum().getAlbumId())));
        }
    }
}
