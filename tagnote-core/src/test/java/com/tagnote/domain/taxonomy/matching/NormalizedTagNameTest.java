package com.tagnote.domain.taxonomy.matching;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NormalizedTagNameTest {

    private final TagNameNormalizer normalizer = new TagNameNormalizer();

    @Test
    void 공백과_하이픈_표기_차이는_같은_matchKey가_된다() {
        assertThat(key("bossa nova")).isEqualTo("bossanova");
        assertThat(key("Bossa-Nova")).isEqualTo("bossanova");
        assertThat(key("Bossanova")).isEqualTo("bossanova");

        assertThat(key("post-rock")).isEqualTo("postrock");
        assertThat(key("Post Rock")).isEqualTo("postrock");
    }

    @Test
    void 단어_하나짜리_이름은_그대로_matchKey가_된다() {
        assertThat(key("Shoegaze")).isEqualTo("shoegaze");
        assertThat(key("R&B")).isEqualTo("r&b");
    }

    @Test
    void 서로_다른_장르도_matchKey는_겹칠_수_있다() {
        assertThat(key("hyper techno")).isEqualTo(key("hypertechno")).isEqualTo("hypertechno");
        assertThat(normalizer.normalize("hyper techno")).isNotEqualTo(normalizer.normalize("hypertechno"));
    }

    @Test
    void 구분자만으로_된_이름은_빈_키_대신_정규화_이름을_쓴다() {
        assertThat(key("-")).isEqualTo("-");
        assertThat(key("- -")).isEqualTo("- -");
    }

    private String key(String rawName) {
        return normalizer.normalize(rawName).matchKey();
    }
}
