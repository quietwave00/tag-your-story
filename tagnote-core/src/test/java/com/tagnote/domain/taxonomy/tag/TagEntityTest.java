package com.tagnote.domain.taxonomy.tag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TagEntityTest {

    @Test
    void 생성할_때_정규화_이름과_matchKey를_함께_계산한다() {
        TagEntity tag = TagEntity.create("Bossa-Nova", TagType.GENRE, TagStatus.ACTIVE, null);

        assertThat(tag.getName()).isEqualTo("Bossa-Nova");
        assertThat(tag.getNormalizedName()).isEqualTo("bossa-nova");
        assertThat(tag.getMatchKey()).isEqualTo("bossanova");
    }

    @Test
    void 태그를_비활성화할_수_있다() {
        TagEntity tag = TagEntity.create("idm", TagType.GENRE, TagStatus.ACTIVE, null);
        tag.changeStatus(TagStatus.DEPRECATED);
        assertThat(tag.getStatus()).isEqualTo(TagStatus.DEPRECATED);
        assertThatThrownBy(() -> tag.changeStatus(null)).isInstanceOf(NullPointerException.class);
    }
}
