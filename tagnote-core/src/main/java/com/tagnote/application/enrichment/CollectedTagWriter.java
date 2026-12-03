package com.tagnote.application.enrichment;

import com.tagnote.application.catalog.importer.CatalogExternalIdentityWriteService;
import com.tagnote.application.enrichment.model.ProviderEnrichmentResult;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.ExternalTagInput;
import com.tagnote.application.enrichment.model.ObservationProcessingResult;
import com.tagnote.application.resolution.TagResolutionService;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.domain.enrichment.subject.SubjectType;
import com.tagnote.domain.taxonomy.matching.TagMatchResult;
import com.tagnote.domain.taxonomy.matching.TagNameNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CollectedTagWriter {
    private final TagBootstrapService bootstrap;
    private final ObservationProcessingService observations;
    private final TagResolutionService resolver;
    private final CatalogExternalIdentityWriteService identities;
    private final AlbumInheritanceRefreshService inheritance;
    private final TagNameNormalizer normalizer;

    public void persist(SubjectRef ref, ProviderEnrichmentResult result) {
        boolean track = ref.type() == SubjectType.TRACK;
        if (result.status() == ProviderEnrichmentStatus.TIMEOUT || result.status() == ProviderEnrichmentStatus.FAILED) return;
        if (track) identities.attach(ref.subjectId(), result.identityMatch());
        List<ExternalTagInput> inputs = (track ? result.tags().trackInputs() : result.tags().albumInputs()).stream()
                .filter(i -> i.rawName().length() <= 255 && i.externalRef().length() <= 255 &&
                        normalizer.normalize(i.rawName()).value().length() <= 255).toList();
        if (inputs.isEmpty() && !track) return;
        if (!inputs.isEmpty()) {
            CollectedExternalTags tags = track ? new CollectedExternalTags(List.of(), inputs)
                    : new CollectedExternalTags(inputs, List.of());
            Map<String, TagMatchResult> matches = bootstrap.prepare(tags);
            ObservationProcessingResult processed = observations.processPersisted(ref, inputs, matches);
            resolver.resolve(ref);
            if (!track && processed.createdAssertionCount() > 0) inheritance.refresh(ref.subjectId(), -1);
        } else {
            resolver.resolve(ref);
        }
    }
}
