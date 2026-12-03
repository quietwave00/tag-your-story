package com.tagnote.application.catalog.selection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import java.util.Optional;
import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.AlbumImportService;
import com.tagnote.application.catalog.detail.model.AlbumDetail;
import com.tagnote.application.catalog.detail.AlbumDetailReadService;
import com.tagnote.application.enrichment.TagCollectionService;
import com.tagnote.application.catalog.detail.TagPreviewService;
import com.tagnote.application.catalog.detail.CatalogDetailService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlbumSelectionServiceTest {
    @Mock private AlbumImportService importer;
    @Mock private TagCollectionService collection;
    @Mock private AlbumDetailReadService details;
    @Mock private TagPreviewService previews;
    @Mock private CatalogDetailService catalog;

    @Test
    void 수집_상태를_확인한_뒤_저장된_결과를_반환한다() {
        ImportedAlbum subject = album();
        AlbumDetail saved = new AlbumDetail(subject, List.of());
        when(importer.importAlbum("id")).thenReturn(subject);
        when(details.findResolved(subject)).thenReturn(Optional.of(saved));
        AlbumSelectionService service = new AlbumSelectionService(importer, collection, details, previews, catalog);
        assertThat(service.select("id")).isSameAs(saved);
        verify(collection).collect(subject);
    }

    private ImportedAlbum album() {
        return ImportedAlbum.of(5L, "album-1", "Album", 2024, List.of());
    }
}
