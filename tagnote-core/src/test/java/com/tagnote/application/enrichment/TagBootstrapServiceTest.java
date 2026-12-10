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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

    @Test
    void 표기만_다른_Lastfm_태그는_matchKey로_기존_장르에_매칭하고_새_Tag를_만들지_않는다() {
        TagEntity bossaNova = TagEntity.create("bossa nova", TagType.GENRE, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of());
        when(tags.findByMatchKeyIn(anyCollection())).thenReturn(List.of(bossaNova));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Bossanova"))));

        assertThat(result.get("bossanova").getStatus()).isEqualTo(TagMatchResult.Status.MATCHED);
        assertThat(result.get("bossanova").getMatchedTag()).contains(bossaNova);
        verify(writer, never()).create(anyList());
    }

    @Test
    void 정규화_이름_일치가_matchKey_일치보다_우선한다() {
        TagEntity hypertechno = TagEntity.create("hypertechno", TagType.GENRE, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of(hypertechno));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Hypertechno"))));

        assertThat(result.get("hypertechno").getMatchedTag()).contains(hypertechno);
        verify(tags, never()).findByMatchKeyIn(anyCollection());
        verify(writer, never()).create(anyList());
    }

    @Test
    void matchKey가_ACTIVE_태그_둘을_가리키면_매칭하지_않고_신규_생성_후보가_된다() {
        TagEntity hyperTechno = TagEntity.create("hyper techno", TagType.GENRE, TagStatus.ACTIVE, null);
        TagEntity hypertechno = TagEntity.create("hypertechno", TagType.GENRE, TagStatus.ACTIVE, null);
        TagEntity created = TagEntity.create("Hyper-Techno", TagType.UNCLASSIFIED, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of());
        when(tags.findByMatchKeyIn(anyCollection())).thenReturn(List.of(hyperTechno, hypertechno));
        when(writer.create(anyList())).thenReturn(List.of(created));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Hyper-Techno"))));

        assertThat(result.get("hyper-techno").getMatchedTag()).contains(created);
        verify(writer).create(argThat(candidates -> candidates.size() == 1
                && candidates.get(0).normalizedName().equals("hyper-techno")));
    }

    @Test
    void 미해결_이름의_matchKey는_한_번에_조회하고_ACTIVE_태그만_사용한다() {
        TagEntity bossaNova = TagEntity.create("bossa nova", TagType.GENRE, TagStatus.ACTIVE, null);
        TagEntity deprecatedPostRock = TagEntity.create("post rock", TagType.GENRE, TagStatus.DEPRECATED, null);
        TagEntity shoegaze = TagEntity.create("shoegaze", TagType.GENRE, TagStatus.ACTIVE, null);
        when(aliases.findApprovedByNormalizedAliases(anyCollection())).thenReturn(List.of());
        when(tags.findByNormalizedNameIn(anyCollection())).thenReturn(List.of(shoegaze));
        when(tags.findByMatchKeyIn(anyCollection())).thenReturn(List.of(bossaNova, deprecatedPostRock));

        Map<String, TagMatchResult> result = service.prepare(new CollectedExternalTags(List.of(),
                List.of(lastfm("Bossanova"), lastfm("Bossa-Nova"), lastfm("Post-Rock"), lastfm("Shoegaze"))));

        assertThat(result.get("bossanova").getMatchedTag()).contains(bossaNova);
        assertThat(result.get("bossa-nova").getMatchedTag()).contains(bossaNova);
        assertThat(result.get("shoegaze").getMatchedTag()).contains(shoegaze);
        verify(tags, times(1)).findByMatchKeyIn(argThat(keys ->
                Set.copyOf(keys).equals(Set.of("bossanova", "postrock"))));
        verify(writer).create(argThat(candidates -> candidates.size() == 1
                && candidates.get(0).normalizedName().equals("post-rock")));
    }

    private ExternalTagInput discogs(String name, EvidenceType evidence) {
        return new ExternalTagInput(ExternalTagSource.DISCOGS, name, "discogs:release:test", evidence, 0.9);
    }

    private ExternalTagInput lastfm(String name) {
        return new ExternalTagInput(ExternalTagSource.LASTFM, name, "lastfm:track:test",
                EvidenceType.COMMUNITY_TAG, 0.65);
    }
}
