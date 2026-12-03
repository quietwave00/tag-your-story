package com.tagnote.application.catalog.selection;

import com.tagnote.application.catalog.detail.AlbumDetailReadService;
import com.tagnote.application.catalog.detail.CatalogDetailService;
import com.tagnote.application.catalog.detail.TagPreviewService;
import com.tagnote.application.catalog.detail.model.AlbumDetail;
import com.tagnote.application.catalog.importer.AlbumImportService;
import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.enrichment.diagnostics.EnrichmentDiagnostics;
import com.tagnote.application.enrichment.TagCollectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AlbumSelectionService {
    private final AlbumImportService importer;
    private final TagCollectionService collection;
    private final AlbumDetailReadService details;
    private final TagPreviewService previews;
    private final CatalogDetailService catalogDetails;

    public AlbumDetail select(String spotifyAlbumId) {
        try (EnrichmentDiagnostics.Scope ignored = EnrichmentDiagnostics.open("IMPORT_PIPELINE", "ALBUM")) {
            ImportedAlbum album = importer.importAlbum(spotifyAlbumId);
            EnrichmentDiagnostics.started(album);
            EnrichmentDiagnostics.release(album, catalogDetails);
            collection.collect(album);
            return details.findResolved(album).orElseGet(() -> new AlbumDetail(album, List.of())
                    .withPreview(previews.fromPersistedAlbum(album.getAlbumId())));
        }
    }
}
