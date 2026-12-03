package com.tagnote.application.enrichment;

import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.ExternalTagInput;
import com.tagnote.domain.enrichment.assertion.EvidenceType;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.taxonomy.alias.AliasSource;
import com.tagnote.domain.taxonomy.alias.AliasStatus;
import com.tagnote.domain.taxonomy.alias.TagAliasEntity;
import com.tagnote.domain.taxonomy.matching.TagMatchingService;
import com.tagnote.domain.taxonomy.matching.TagMatchResult;
import com.tagnote.domain.taxonomy.matching.TagNameNormalizer;
import com.tagnote.domain.taxonomy.tag.TagEntity;
import com.tagnote.domain.taxonomy.tag.TagStatus;
import com.tagnote.domain.taxonomy.tag.TagType;
import com.tagnote.infrastructure.persistence.taxonomy.TagAliasJpaRepository;
import com.tagnote.infrastructure.persistence.taxonomy.TagJpaRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TagBootstrapServiceTest {

    private final TagNameNormalizer normalizer = new TagNameNormalizer();
    private final TagAliasJpaRepository aliases = mock(TagAliasJpaRepository.class);
    private final TagJpaRepository tags = mock(TagJpaRepository.class);
    private final TagBootstrapWriteService writer = mock(TagBootstrapWriteService.class);
    private final TagBootstrapService service = new TagBootstrapService(
            normalizer, new TagMatchingService(), aliases, tags, writer);

    @Test
    void Lastfm_단독_미매칭_community_tag를_active_unclassified_Tag로_생성한다() {
        TagEntity created = TagEntity.create("Dream pop",
                TagType.UNCLASSIFIED, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of());
        when(writer.create(anyList())).thenReturn(List.of(created));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Dream pop"), lastfm("dream pop"))));

        assertThat(result.get("dream pop").getMatchedTag()).contains(created);
        verify(writer).create(org.mockito.ArgumentMatchers.argThat(candidates ->
                candidates.size() == 1
                        && candidates.get(0).type() == TagType.UNCLASSIFIED
                        && candidates.get(0).displayName().equals("Dream pop")
                        && candidates.get(0).source() == ExternalTagSource.LASTFM));
    }

    @Test
    void Lastfm_alias가_모호하면_새_Tag를_만들지_않는다() {
        TagEntity first = TagEntity.create("First", TagType.UNCLASSIFIED, TagStatus.ACTIVE, null);
        TagEntity second = TagEntity.create("Second", TagType.UNCLASSIFIED, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of(
                TagAliasEntity.create(first, "Dream pop", normalizer.normalize("Dream pop"),
                        AliasSource.ADMIN, AliasStatus.APPROVED),
                TagAliasEntity.create(second, "Dream pop", normalizer.normalize("Dream pop"),
                        AliasSource.ADMIN, AliasStatus.APPROVED)));
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of());

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Dream pop"))));

        assertThat(result.get("dream pop").getStatus()).isEqualTo(TagMatchResult.Status.AMBIGUOUS);
        verify(writer, never()).create(anyList());
    }

    @Test
    void Lastfm_이름이_비활성_canonical_Tag와_충돌하면_생성하지_않는다() {
        TagEntity inactive = TagEntity.create("Dream pop", TagType.UNCLASSIFIED,
                TagStatus.DEPRECATED, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of(inactive));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Dream pop"))));

        assertThat(result.get("dream pop").getStatus()).isEqualTo(TagMatchResult.Status.UNMATCHED);
        verify(writer, never()).create(anyList());
    }

    @Test
    void 신규_Discogs_태그는_명시적_분류를_따르고_충돌은_미분류로_저장한다() {
        var genre = discogs("Rock", EvidenceType.EXPLICIT_GENRE);
        var style = discogs("Techno", EvidenceType.EXPLICIT_STYLE);
        var conflictingStyle = discogs("Fusion", EvidenceType.EXPLICIT_STYLE);
        var conflictingGenre = discogs("Fusion", EvidenceType.EXPLICIT_GENRE);
        for (var conflict : List.of(List.of(conflictingStyle, conflictingGenre),
                List.of(conflictingGenre, conflictingStyle))) {
            service.prepare(new CollectedExternalTags(List.of(genre, style, lastfm("Techno")), conflict));
        }
        verify(writer, org.mockito.Mockito.times(2)).create(org.mockito.ArgumentMatchers.argThat(candidates ->
                candidates.stream().collect(java.util.stream.Collectors.toMap(
                        TagBootstrapService.NameCandidate::normalizedName, TagBootstrapService.NameCandidate::type))
                        .equals(Map.of("rock", TagType.GENRE, "techno", TagType.STYLE,
                                "fusion", TagType.UNCLASSIFIED))));
    }

    @Test
    void 기존_표준_장르는_Discogs_style이_들어와도_유지한다() {
        var standard = TagEntity.create("House", TagType.GENRE, TagStatus.ACTIVE, null);
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of(standard));
        var matches = service.prepare(new CollectedExternalTags(
                List.of(discogs("House", EvidenceType.EXPLICIT_STYLE)), List.of()));
        assertThat(matches.get("house").getMatchedTag()).contains(standard);
        assertThat(standard.getType()).isEqualTo(TagType.GENRE);
        verify(writer, never()).create(anyList());
    }

    private ExternalTagInput discogs(String name, EvidenceType evidence) {
        return new ExternalTagInput(ExternalTagSource.DISCOGS, name, "discogs:release:test", evidence, 0.9);
    }

    private ExternalTagInput lastfm(String name) {
        return new ExternalTagInput(ExternalTagSource.LASTFM, name, "lastfm:track:test",
                EvidenceType.COMMUNITY_TAG, 0.65);
    }
}
