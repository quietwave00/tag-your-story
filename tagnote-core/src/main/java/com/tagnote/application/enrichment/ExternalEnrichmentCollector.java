package com.tagnote.application.enrichment;

import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.diagnostics.EnrichmentDiagnostics;
import com.tagnote.application.enrichment.exception.ExternalProviderException;
import com.tagnote.application.enrichment.model.CatalogExternalIdentityMatch;
import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.ExternalEnrichmentCollection;
import com.tagnote.application.enrichment.model.EnrichmentDeadline;
import com.tagnote.application.enrichment.model.ProviderEnrichmentResult;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.port.ExternalTagProvider;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiFunction;

@Slf4j
@Service
public class ExternalEnrichmentCollector {

    public static final String EXECUTOR = "externalEnrichmentExecutor";
    public static final String MUSICBRAINZ_EXECUTOR = "musicBrainzEnrichmentExecutor";

    private final List<ExternalTagProvider> providers;
    private final ExecutorService executor;
    private final ExecutorService musicBrainzExecutor;
    private final ExternalEnrichmentProperties properties;
    public ExternalEnrichmentCollector(List<ExternalTagProvider> providers,
            @Qualifier(EXECUTOR) ExecutorService executor,
            @Qualifier(MUSICBRAINZ_EXECUTOR) ExecutorService musicBrainzExecutor,
            ExternalEnrichmentProperties properties) {
        this.providers = providers.stream()
                .sorted(Comparator.comparing(ExternalTagProvider::source))
                .toList();
        if (this.providers.stream().map(ExternalTagProvider::source).distinct().count() != providers.size()) {
            throw new IllegalStateException("Duplicate external tag provider");
        }
        this.executor = executor;
        this.musicBrainzExecutor = musicBrainzExecutor;
        this.properties = properties;
    }

    public ExternalEnrichmentCollection collect(ImportedTrack track) {
        return collect(track.getCatalogTrackId(), (provider, deadline) -> provider.collect(track, deadline));
    }

    public ExternalEnrichmentCollection collectAlbum(ImportedAlbum album) {
        return collect(album.getAlbumId(), (provider, deadline) -> provider.collectAlbum(album, deadline));
    }

    ExternalEnrichmentCollection collect(
            long subjectId,
            BiFunction<ExternalTagProvider, EnrichmentDeadline, ProviderEnrichmentResult> operation
    ) {
        if (providers.isEmpty()) {
            EnrichmentDiagnostics.event("enrichment_completed", Map.of("providers", List.of(),
                    "reason", "NO_PROVIDERS"));
            return ExternalEnrichmentCollection.empty();
        }

        EnrichmentDeadline deadline = EnrichmentDeadline.afterMillis(properties.getTotalFirstLoadBudgetMs());
        EnrichmentDiagnostics.Context context = EnrichmentDiagnostics.current();
        Map<ExternalTagSource, CompletableFuture<ProviderEnrichmentResult>> futures = new EnumMap<>(
                ExternalTagSource.class
        );
        Map<ExternalTagSource, Long> startedAt = new EnumMap<>(ExternalTagSource.class);
        for (ExternalTagProvider provider : providers) {
            startedAt.put(provider.source(), System.nanoTime());
            futures.put(
                    provider.source(),
                    CompletableFuture.supplyAsync(() -> {
                        try (EnrichmentDiagnostics.Scope ignored = EnrichmentDiagnostics.install(context)) {
                            return collectProvider(provider, subjectId, deadline, operation);
                        }
                    }, executorFor(provider))
            );
        }

        CompletableFuture<Void> all = CompletableFuture.allOf(
                futures.values().toArray(CompletableFuture[]::new)
        );
        boolean timedOut = false;
        try {
            all.get(deadline.remainingMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            timedOut = true;
        } catch (InterruptedException interrupted) {
            futures.values().forEach(future -> future.cancel(true));
            Thread.currentThread().interrupt();
            throw new IllegalStateException("External enrichment was interrupted", interrupted);
        } catch (ExecutionException execution) {
            futures.values().forEach(future -> future.cancel(true));
            throw propagateUnexpected(execution.getCause());
        }

        List<ProviderEnrichmentResult> results = new ArrayList<>();
        for (ExternalTagProvider provider : providers) {
            CompletableFuture<ProviderEnrichmentResult> future = futures.get(provider.source());
            if (!future.isDone()) {
                future.cancel(true);
                ProviderEnrichmentResult timeout = ProviderEnrichmentResult.withoutData(
                        provider.source(), ProviderEnrichmentStatus.TIMEOUT
                );
                logResult(subjectId, timeout, "total first-load budget exceeded");
                diagnosticResult(timeout, TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - startedAt.get(provider.source())), true);
                results.add(timeout);
                continue;
            }
            try {
                ProviderEnrichmentResult result = future.join();
                if (result.status() == ProviderEnrichmentStatus.SUCCESS
                        || result.status() == ProviderEnrichmentStatus.EMPTY) {
                    logResult(subjectId, result, null);
                }
                diagnosticResult(result, TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - startedAt.get(provider.source())),
                        result.status() == ProviderEnrichmentStatus.TIMEOUT);
                results.add(result);
            } catch (RuntimeException unexpected) {
                throw propagateUnexpected(unexpected.getCause() == null ? unexpected : unexpected.getCause());
            }
        }
        if (timedOut) {
            log.debug("External enrichment budget exhausted. catalogSubjectId={}", subjectId);
        }
        if (EnrichmentDiagnostics.enabled()) EnrichmentDiagnostics.event("enrichment_completed", Map.of("providers", results.stream()
                .map(result -> Map.of("source", result.source().name(), "status", result.status().name(),
                        "albumTagCount", result.tags().albumInputs().size(),
                        "trackTagCount", result.tags().trackInputs().size())).toList()));
        return aggregate(results);
    }

    private ExecutorService executorFor(ExternalTagProvider provider) {
        // MusicBrainz requests are serialized by the request gate. Its waits run on dedicated threads so the
        // other providers' branches are not starved in the shared queue.
        return provider.source() == ExternalTagSource.MUSICBRAINZ ? musicBrainzExecutor : executor;
    }

    private ProviderEnrichmentResult collectProvider(
            ExternalTagProvider provider,
            long subjectId,
            EnrichmentDeadline deadline,
            BiFunction<ExternalTagProvider, EnrichmentDeadline, ProviderEnrichmentResult> operation
    ) {
        try (EnrichmentDeadline.Binding ignored = deadline.bind()) {
            ProviderEnrichmentResult result = operation.apply(provider, deadline);
            if (result.source() != provider.source()) {
                throw new IllegalStateException("Provider returned a mismatched source: " + provider.source());
            }
            return result;
        } catch (ExternalProviderException externalFailure) {
            ProviderEnrichmentResult result = ProviderEnrichmentResult.withoutData(
                    provider.source(), externalFailure.getStatus()
            );
            logResult(subjectId, result, externalFailure.getMessage());
            return result;
        }
    }

    private void diagnosticResult(ProviderEnrichmentResult result, long elapsedMs, boolean timedOut) {
        if (!EnrichmentDiagnostics.enabled()) return;
        EnrichmentDiagnostics.event("provider_completed", Map.of(
                "provider", result.source().name(), "status", result.status().name(),
                "albumTagCount", result.tags().albumInputs().size(),
                "trackTagCount", result.tags().trackInputs().size(),
                "albumTags", EnrichmentDiagnostics.bounded(result.tags().albumInputs().stream()
                        .map(tag -> Map.of("name", tag.rawName(), "externalRef", tag.externalRef())).toList()),
                "trackTags", EnrichmentDiagnostics.bounded(result.tags().trackInputs().stream()
                        .map(tag -> Map.of("name", tag.rawName(), "externalRef", tag.externalRef())).toList()),
                "recordingId", result.identityMatch().musicBrainzRecordingId() == null
                        ? "" : result.identityMatch().musicBrainzRecordingId(),
                "elapsedMs", elapsedMs, "timedOut", timedOut));
    }

    private ExternalEnrichmentCollection aggregate(List<ProviderEnrichmentResult> results) {
        CollectedExternalTags tags = CollectedExternalTags.empty();
        String recordingId = null;
        for (ProviderEnrichmentResult result : results) {
            tags = tags.merge(result.tags());
            CatalogExternalIdentityMatch identity = result.identityMatch();
            recordingId = mergeIdentity(recordingId, identity.musicBrainzRecordingId(), "Recording");
        }
        return new ExternalEnrichmentCollection(
                tags,
                new CatalogExternalIdentityMatch(recordingId),
                results
        );
    }

    private String mergeIdentity(String current, String candidate, String type) {
        if (candidate == null) {
            return current;
        }
        if (current != null && !current.equals(candidate)) {
            throw new IllegalStateException("Conflicting MusicBrainz " + type + " matches");
        }
        return candidate;
    }

    private RuntimeException propagateUnexpected(Throwable cause) {
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        return new IllegalStateException("Unexpected external enrichment failure", cause);
    }

    private void logResult(long subjectId, ProviderEnrichmentResult result, String detail) {
        if (result.status() == ProviderEnrichmentStatus.SUCCESS
                || result.status() == ProviderEnrichmentStatus.EMPTY) {
            log.debug(
                    "External enrichment completed. provider={}, catalogSubjectId={}, status={}",
                    result.source(), subjectId, result.status()
            );
            return;
        }
        log.warn(
                "External enrichment branch failed. provider={}, catalogSubjectId={}, status={}, detail={}",
                result.source(), subjectId, result.status(), detail
        );
    }
}
