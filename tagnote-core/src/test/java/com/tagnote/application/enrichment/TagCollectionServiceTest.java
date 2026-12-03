package com.tagnote.application.enrichment;

import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.model.ImportedArtist;
import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.model.CatalogExternalIdentityMatch;
import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.ExternalTagInput;
import com.tagnote.application.enrichment.model.ProviderEnrichmentResult;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.port.ExternalTagProvider;
import com.tagnote.application.enrichment.port.TagCollectionState;
import com.tagnote.application.enrichment.port.TagCollectionState.Availability;
import com.tagnote.application.enrichment.port.TagCollectionState.Claim;
import com.tagnote.domain.enrichment.assertion.EvidenceType;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.infrastructure.persistence.resolution.SubjectTagResolvedJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TagCollectionServiceTest {

    private static final ExternalTagSource SOURCE = ExternalTagSource.MUSICBRAINZ;
    private static final ImportedAlbum ALBUM = ImportedAlbum.of(2L, "spotify-album", "Album", 2026,
            List.of(ImportedArtist.of(1L, "spotify-artist", "Artist", 0)));
    private static final SubjectRef ALBUM_REF = SubjectRef.album(2L);

    private final ExecutorService executor = Executors.newFixedThreadPool(1);
    private final ExternalTagProvider provider = mock(ExternalTagProvider.class);
    private final TagCollectionState states = mock(TagCollectionState.class);
    private final CollectedTagWriter writer = mock(CollectedTagWriter.class);

    @AfterEach
    void shutdown() {
        executor.shutdownNow();
    }

    @Test
    void 예산_이후_도착한_성공결과도_유효한_소유권으로_저장한다() {
        TagCollectionService service = service(200);
        ProviderEnrichmentResult late = ProviderEnrichmentResult.completed(SOURCE, new CollectedExternalTags(
                List.of(new ExternalTagInput(SOURCE, "Shoegaze", "musicbrainz:release-group:rg",
                        EvidenceType.EXPLICIT_GENRE, 0.75)), List.of()), CatalogExternalIdentityMatch.none());
        when(states.completed(ALBUM_REF)).thenReturn(Set.of());
        when(states.claim(ALBUM_REF, SOURCE)).thenReturn(new Claim(false, "token"));
        when(states.publish(eq(ALBUM_REF), eq(SOURCE), eq("token"), any(), any())).thenAnswer(invocation -> {
            invocation.<Runnable>getArgument(4).run();
            return true;
        });
        when(provider.collectAlbum(any(), any())).thenAnswer(invocation -> {
            Thread.sleep(500);
            return late;
        });

        service.collect(ALBUM);

        verify(states, timeout(3_000)).publish(eq(ALBUM_REF), eq(SOURCE), eq("token"),
                eq(ProviderEnrichmentStatus.SUCCESS), any());
        ArgumentCaptor<ProviderEnrichmentResult> persisted = ArgumentCaptor.forClass(ProviderEnrichmentResult.class);
        verify(writer, timeout(3_000)).persist(eq(ALBUM_REF), persisted.capture());
        assertThat(persisted.getValue().tags().albumInputs()).extracting(ExternalTagInput::rawName)
                .containsExactly("Shoegaze");
    }

    @Test
    void 다른_요청이_소유중이면_잠금없는_상태조회로_대기하고_완료결과를_재사용한다() {
        TagCollectionService service = service(3_000);
        when(states.completed(ALBUM_REF)).thenReturn(Set.of());
        when(states.claim(ALBUM_REF, SOURCE)).thenReturn(new Claim(false, null));
        when(states.availability(ALBUM_REF, SOURCE))
                .thenReturn(Availability.BUSY, Availability.BUSY, Availability.REUSABLE);

        service.collect(ALBUM);

        verify(states, times(1)).claim(ALBUM_REF, SOURCE);
        verify(states, times(3)).availability(ALBUM_REF, SOURCE);
        verify(provider, never()).collectAlbum(any(), any());
        verify(states, never()).publish(any(), any(), any(), any(), any());
    }

    @Test
    void 소유권이_만료되면_다시_획득해_요청한다() {
        TagCollectionService service = service(3_000);
        when(states.completed(ALBUM_REF)).thenReturn(Set.of());
        when(states.claim(ALBUM_REF, SOURCE)).thenReturn(new Claim(false, null), new Claim(false, "token"));
        when(states.availability(ALBUM_REF, SOURCE)).thenReturn(Availability.CLAIMABLE);
        when(states.publish(eq(ALBUM_REF), eq(SOURCE), eq("token"), any(), any())).thenReturn(true);
        when(provider.collectAlbum(any(), any())).thenReturn(
                ProviderEnrichmentResult.withoutData(SOURCE, ProviderEnrichmentStatus.EMPTY));

        service.collect(ALBUM);

        verify(states, times(2)).claim(ALBUM_REF, SOURCE);
        verify(provider).collectAlbum(any(), any());
        verify(states).publish(eq(ALBUM_REF), eq(SOURCE), eq("token"), eq(ProviderEnrichmentStatus.EMPTY), any());
    }

    private TagCollectionService service(long budgetMs) {
        when(provider.source()).thenReturn(SOURCE);
        ExternalEnrichmentProperties properties = new ExternalEnrichmentProperties();
        properties.setTotalFirstLoadBudgetMs(budgetMs);
        ExternalEnrichmentCollector collector = new ExternalEnrichmentCollector(List.of(provider), executor, executor,
                properties);
        return new TagCollectionService(collector, List.of(provider), states, writer,
                mock(AlbumInheritanceRefreshService.class), mock(SubjectTagResolvedJpaRepository.class));
    }
}
