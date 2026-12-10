package com.tagnote.application.enrichment;

import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.diagnostics.EnrichmentDiagnostics;
import com.tagnote.application.enrichment.model.ExternalTagInput;
import com.tagnote.domain.enrichment.assertion.EvidenceType;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.taxonomy.alias.TagAliasEntity;
import com.tagnote.domain.taxonomy.matching.NormalizedTagName;
import com.tagnote.domain.taxonomy.matching.TagMatchResult;
import com.tagnote.domain.taxonomy.matching.TagMatchingService;
import com.tagnote.domain.taxonomy.matching.TagNameNormalizer;
import com.tagnote.domain.taxonomy.tag.TagEntity;
import com.tagnote.domain.taxonomy.tag.TagStatus;
import com.tagnote.domain.taxonomy.tag.TagType;
import com.tagnote.infrastructure.persistence.taxonomy.TagAliasJpaRepository;
import com.tagnote.infrastructure.persistence.taxonomy.TagJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class TagBootstrapService {
    private final TagNameNormalizer normalizer;
    private final TagMatchingService matching;
    private final TagAliasJpaRepository aliases;
    private final TagJpaRepository tags;
    private final TagBootstrapWriteService writer;

    public Map<String, TagMatchResult> prepare(CollectedExternalTags collected) {
        Map<String, List<ExternalTagInput>> names = Stream.concat(
                        collected.albumInputs().stream(), collected.trackInputs().stream())
                .filter(input -> input.rawName().length() <= 255)
                .collect(Collectors.groupingBy(input -> normalizer.normalize(input.rawName()).value(),
                        LinkedHashMap::new, Collectors.toList()));
        names.keySet().removeIf(name -> name.length() > 255);
        if (names.isEmpty()) {
            EnrichmentDiagnostics.event("tag_bootstrap_completed", Map.of(
                    "inputNames", 0, "existingMatched", 0, "matchKeyMatched", 0, "created", 0,
                    "unmatched", 0));
            return Map.of();
        }
        Set<String> keys = names.keySet();
        Map<String, List<TagAliasEntity>> aliasesByName = aliases.findApprovedByNormalizedAliases(keys)
                .stream().collect(Collectors.groupingBy(TagAliasEntity::getNormalizedAlias));
        Map<String, TagEntity> canonical = tags.findByNormalizedNameIn(keys).stream()
                .collect(Collectors.toMap(TagEntity::getNormalizedName, tag -> tag));
        Map<String, TagMatchResult> result = new HashMap<>();
        List<String> unresolved = new ArrayList<>();
        List<NameCandidate> missing = new ArrayList<>();
        int createdCount = 0;
        Set<String> createdNames = new java.util.HashSet<>();
        for (String name : keys) {
            TagMatchResult alias = matching.match(normalizer.normalize(name),
                    aliasesByName.getOrDefault(name, List.of()));
            if (alias.getStatus() != TagMatchResult.Status.UNMATCHED) {
                result.put(name, alias);
            } else if (canonical.containsKey(name)) {
                TagEntity tag = canonical.get(name);
                result.put(name, tag.getStatus() == TagStatus.ACTIVE
                        ? TagMatchResult.matched(tag) : TagMatchResult.unmatched());
            } else {
                unresolved.add(name);
            }
        }
        Map<String, List<TagEntity>> activeByMatchKey = findActiveByMatchKey(unresolved);
        int matchKeyMatched = 0;
        for (String name : unresolved) {
            List<TagEntity> keyed = activeByMatchKey.getOrDefault(matchKey(name), List.of());
            if (keyed.size() == 1) {
                result.put(name, TagMatchResult.matched(keyed.get(0)));
                matchKeyMatched++;
            } else {
                // No tag, or several distinct genres share the key (hyper techno / hypertechno).
                newCandidate(name, names.get(name)).ifPresent(missing::add);
            }
        }
        if (!missing.isEmpty()) {
            List<TagEntity> created;
            try {
                created = writer.create(missing);
                createdCount = created.size();
                created.stream().map(TagEntity::getNormalizedName).forEach(createdNames::add);
            } catch (TagBootstrapWriteService.TagDuplicateException conflict) {
                if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
                    throw conflict; // The caller must retry the entire publication in a fresh transaction.
                }
                // The failed transaction has rolled back. Re-read every requested name once.
                created = new ArrayList<>(tags.findByNormalizedNameIn(
                        missing.stream().map(NameCandidate::normalizedName).toList()));
                Set<String> existingNames = created.stream().map(TagEntity::getNormalizedName)
                        .collect(Collectors.toSet());
                List<NameCandidate> remaining = missing.stream()
                        .filter(candidate -> !existingNames.contains(candidate.normalizedName())).toList();
                if (!remaining.isEmpty()) {
                    List<TagEntity> inserted = writer.create(remaining);
                    createdCount = inserted.size();
                    inserted.stream().map(TagEntity::getNormalizedName).forEach(createdNames::add);
                    created.addAll(inserted);
                }
            }
            for (TagEntity tag : created) {
                result.put(tag.getNormalizedName(), tag.getStatus() == TagStatus.ACTIVE
                        ? TagMatchResult.matched(tag) : TagMatchResult.unmatched());
            }
        }
        if (EnrichmentDiagnostics.enabled()) EnrichmentDiagnostics.event("tag_bootstrap_completed", Map.of(
                "inputNames", names.size(), "existingMatched", result.values().stream()
                        .filter(TagMatchResult::isMatched).count() - createdCount,
                "matchKeyMatched", matchKeyMatched,
                "created", createdCount,
                "lastfmOnlyCreated", missing.stream().filter(candidate ->
                        candidate.source() == ExternalTagSource.LASTFM
                                && createdNames.contains(candidate.normalizedName())).count(),
                "unmatched", names.size() - result.values().stream().filter(TagMatchResult::isMatched).count()));
        return Map.copyOf(result);
    }

    /** One query for every name that neither an approved alias nor an exact normalized name resolved. */
    private Map<String, List<TagEntity>> findActiveByMatchKey(List<String> unresolved) {
        if (unresolved.isEmpty()) {
            return Map.of();
        }
        Set<String> matchKeys = unresolved.stream().map(this::matchKey).collect(Collectors.toSet());
        return tags.findByMatchKeyIn(matchKeys).stream()
                .filter(tag -> tag.getStatus() == TagStatus.ACTIVE)
                .collect(Collectors.groupingBy(TagEntity::getMatchKey));
    }

    private String matchKey(String normalizedName) {
        return new NormalizedTagName(normalizedName).matchKey();
    }

    private int priority(ExternalTagInput input) {
        return switch (input.source()) {
            case MUSICBRAINZ -> 0;
            case DISCOGS -> 1;
            case LASTFM -> 2;
        };
    }

    private boolean eligible(ExternalTagInput input) {
        return (input.source() == ExternalTagSource.MUSICBRAINZ
                && input.evidenceType() == EvidenceType.EXPLICIT_GENRE)
                || (input.source() == ExternalTagSource.DISCOGS
                && (input.evidenceType() == EvidenceType.EXPLICIT_GENRE
                || input.evidenceType() == EvidenceType.EXPLICIT_STYLE))
                || (input.source() == ExternalTagSource.LASTFM
                && input.evidenceType() == EvidenceType.COMMUNITY_TAG);
    }

    private Optional<NameCandidate> newCandidate(String name, List<ExternalTagInput> inputs) {
        List<ExternalTagInput> eligibleInputs = inputs.stream().filter(this::eligible).toList();
        return eligibleInputs.stream().min(Comparator.comparingInt(this::priority))
                .map(preferred -> new NameCandidate(name, preferred.rawName(), initialType(eligibleInputs),
                        preferred.source()));
    }

    private TagType initialType(List<ExternalTagInput> inputs) {
        boolean genre = inputs.stream().anyMatch(input -> input.evidenceType() == EvidenceType.EXPLICIT_GENRE);
        boolean style = inputs.stream().anyMatch(input -> input.evidenceType() == EvidenceType.EXPLICIT_STYLE);
        if (genre && !style) return TagType.GENRE;
        if (style && !genre) return TagType.STYLE;
        return TagType.UNCLASSIFIED;
    }

    public record NameCandidate(String normalizedName, String displayName, TagType type,
                                ExternalTagSource source) {}
}
