package com.tagnote.domain.taxonomy.tag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TagEntityTest {

    @Test
    void 태그를_비활성화할_수_있다() {
        TagEntity tag = TagEntity.create("idm", TagType.GENRE, TagStatus.ACTIVE, null);
        tag.changeStatus(TagStatus.DEPRECATED);
        assertThat(tag.getStatus()).isEqualTo(TagStatus.DEPRECATED);
        assertThatThrownBy(() -> tag.changeStatus(null)).isInstanceOf(NullPointerException.class);
    }
}
