package com.tagnote.application.enrichment;

import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.enrichment.exception.ExternalProviderException;
import com.tagnote.application.enrichment.model.ProviderEnrichmentResult;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.model.CatalogExternalIdentityMatch;
import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.EnrichmentDeadline;
import com.tagnote.application.enrichment.port.ExternalTagProvider;
import com.tagnote.application.enrichment.port.TagCollectionState;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.application.enrichment.diagnostics.EnrichmentDiagnostics;
import com.tagnote.domain.resolution.ResolutionReason;
import com.tagnote.domain.resolution.SubjectTagResolvedEntity;
import com.tagnote.infrastructure.persistence.resolution.SubjectTagResolvedJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class TagCollectionService {
    private static final long INITIAL_WAIT_MS = 50;
    private static final long MAX_WAIT_MS = 400;

    private final ExternalEnrichmentCollector collector;
    private final List<ExternalTagProvider> providers;
    private final TagCollectionState states;
    private final CollectedTagWriter writer;
    private final AlbumInheritanceRefreshService inheritance;

    private final SubjectTagResolvedJpaRepository resolved;

    public ImportedTrack collect(ImportedTrack track) {
        ImportedTrack identified = track.withMusicBrainzRecordingId(collect(track.getAlbum(), track).musicBrainzRecordingId());
        if (!providers.isEmpty()) inheritance.initializeMissing(track);
        report(SubjectRef.track(track.getCatalogTrackId()));
        return identified;
    }

    public void collect(ImportedAlbum album) {
        collect(album, null);
        report(SubjectRef.album(album.getAlbumId()));
    }

    private void report(SubjectRef subject) {
        if (!EnrichmentDiagnostics.enabled()) return;
        List<SubjectTagResolvedEntity> rows = resolved.findAllBySubjectWithTag(subject.type(), subject.subjectId());
        long inherited = rows.stream().filter(row ->
                row.getResolutionReason() == ResolutionReason.INHERITED_FROM_ALBUM).count();
        EnrichmentDiagnostics.event("tag_calculation_completed", Map.of(
                "resolvedDirectCount", rows.size() - inherited, "resolvedInheritedCount", inherited,
                "resolved", EnrichmentDiagnostics.bounded(rows.stream().map(row -> Map.of(
                        "tagId", row.getTag().getTagId(), "name", row.getTag().getName(),
                        "score", row.getScore(), "reason", row.getResolutionReason().name(),
                        "status", row.getStatus().name())).toList())));
    }

    private CatalogExternalIdentityMatch collect(ImportedAlbum album, ImportedTrack track) {
        if (providers.isEmpty()) return CatalogExternalIdentityMatch.none();
        SubjectRef albumRef = SubjectRef.album(album.getAlbumId());
        Set<ExternalTagSource> albums = states.completed(albumRef);
        Set<ExternalTagSource> tracks = track == null ? Set.of() : states.completed(SubjectRef.track(track.getCatalogTrackId()));
        if (providers.stream().allMatch(p -> albums.contains(p.source()) &&
                (track == null || p.source() == ExternalTagSource.DISCOGS || tracks.contains(p.source())))) {
            EnrichmentDiagnostics.event("import_skipped", Map.of("reason", "PROVIDERS_COMPLETED"));
            return CatalogExternalIdentityMatch.none();
        }
        return collector.collect(album.getAlbumId(), (provider, deadline) -> {
            ExternalTagSource source = provider.source();
            ProviderEnrichmentResult direct = ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.EMPTY);
            if (track != null && source != ExternalTagSource.DISCOGS && !tracks.contains(source)) {
                direct = fetch(SubjectRef.track(track.getCatalogTrackId()), source, deadline,
                        () -> provider.collectTrackDirect(track, deadline));
            }
            ImportedTrack identified = track == null ? null : track.withMusicBrainzRecordingId(direct.identityMatch().musicBrainzRecordingId());
            ProviderEnrichmentResult release = albums.contains(source)
                    ? ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.EMPTY)
                    : fetch(albumRef, source, deadline, () -> identified == null
                        ? provider.collectAlbum(album, deadline) : provider.collectAlbumFromTrack(identified, deadline));
            CollectedExternalTags tags = direct.tags().merge(release.tags());
            for (ProviderEnrichmentStatus failure : List.of(ProviderEnrichmentStatus.TIMEOUT, ProviderEnrichmentStatus.FAILED)) {
                if (direct.status() == failure || release.status() == failure)
                    return new ProviderEnrichmentResult(source, failure, tags, direct.identityMatch());
            }
            return ProviderEnrichmentResult.completed(source, tags, direct.identityMatch());
        }).identityMatch();
    }

    private ProviderEnrichmentResult fetch(SubjectRef ref, ExternalTagSource source, EnrichmentDeadline deadline,
                                           Supplier<ProviderEnrichmentResult> request) {
        long waitMs = INITIAL_WAIT_MS;
        while (deadline.remainingMillis() > 0 && !Thread.currentThread().isInterrupted()) {
            TagCollectionState.Claim claim = states.claim(ref, source);
            if (claim.reusable()) return ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.EMPTY);
            if (claim.token() != null) return request(ref, source, claim.token(), request);
            // Another request owns the lease. Poll without locking the Album row until it can be reused or claimed.
            TagCollectionState.Availability availability = TagCollectionState.Availability.BUSY;
            while (availability == TagCollectionState.Availability.BUSY
                    && deadline.remainingMillis() > 0 && !Thread.currentThread().isInterrupted()) {
                sleep(Math.min(waitMs, deadline.remainingMillis()));
                waitMs = Math.min(waitMs * 2, MAX_WAIT_MS);
                availability = states.availability(ref, source);
            }
            if (availability == TagCollectionState.Availability.REUSABLE)
                return ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.EMPTY);
        }
        return ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.TIMEOUT);
    }

    private ProviderEnrichmentResult request(SubjectRef ref, ExternalTagSource source, String token,
                                             Supplier<ProviderEnrichmentResult> request) {
        try {
            // A result that arrives after the first-load budget is still published while the lease token is
            // valid, so the next import reuses it instead of repeating the same external request.
            ProviderEnrichmentResult result = request.get();
            if (result.source() != source) throw new IllegalStateException("Provider source mismatch");
            Runnable write = () -> writer.persist(ref, result);
            boolean published;
            try {
                published = states.publish(ref, source, token, result.status(), write);
            } catch (TagBootstrapWriteService.TagDuplicateException duplicate) {
                published = states.publish(ref, source, token, result.status(), write);
            }
            return published ? result : ProviderEnrichmentResult.withoutData(source, ProviderEnrichmentStatus.TIMEOUT);
        } catch (ExternalProviderException ex) {
            states.publish(ref, source, token, ex.getStatus(), () -> {});
            return ProviderEnrichmentResult.withoutData(source, ex.getStatus());
        } catch (RuntimeException ex) {
            states.publish(ref, source, token, ProviderEnrichmentStatus.FAILED, () -> {});
            throw ex;
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

}
