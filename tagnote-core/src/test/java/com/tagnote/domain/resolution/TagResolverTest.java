package com.tagnote.domain.resolution;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TagResolverTest {

    private final TagResolver resolver = new TagResolver();

    @Test
    void 같은_canonical_tag의_score는_max이고_minimum_경계값은_포함한다() {
        Set<Long> activeTagIds = Set.of(1L, 3L, 4L);

        List<ResolvedTagCandidate> result = resolver.resolve(List.of(
                new DirectTagEvidence(1L, 0.7),
                new DirectTagEvidence(1L, 0.9),
                new DirectTagEvidence(3L, 0.5),
                new DirectTagEvidence(4L, 0.49)
        ), activeTagIds, 0.5);

        assertThat(result).containsExactly(
                ResolvedTagCandidate.automatic(1L, 0.9),
                ResolvedTagCandidate.automatic(3L, 0.5)
        );
    }

    @Test
    void 입력_순서가_달라도_결과와_score는_같고_반복_계산해도_drift가_없다() {
        Set<Long> activeTagIds = Set.of(1L, 2L);
        List<DirectTagEvidence> firstOrder = List.of(
                new DirectTagEvidence(2L, 0.8), new DirectTagEvidence(1L, 0.6)
        );
        List<DirectTagEvidence> reverseOrder = List.of(
                new DirectTagEvidence(1L, 0.6), new DirectTagEvidence(2L, 0.8)
        );

        assertThat(resolver.resolve(firstOrder, activeTagIds, 0.5))
                .isEqualTo(resolver.resolve(reverseOrder, activeTagIds, 0.5))
                .isEqualTo(resolver.resolve(firstOrder, activeTagIds, 0.5));
    }
}
