package com.tagnote.domain.catalog.album;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AlbumEntityTest {

    @Test
    void 커버_이미지의_빈값과_NO_IMAGE와_길이초과는_null로_저장한다() {
        assertThat(AlbumEntity.create("A", "a", 2026, null).getImageUrl()).isNull();
        assertThat(AlbumEntity.create("A", "a", 2026, " ").getImageUrl()).isNull();
        assertThat(AlbumEntity.create("A", "a", 2026, "NO_IMAGE").getImageUrl()).isNull();
        assertThat(AlbumEntity.create("A", "a", 2026, "x".repeat(AlbumEntity.MAX_IMAGE_URL_LENGTH + 1))
                .getImageUrl()).isNull();
        assertThat(AlbumEntity.create("A", "a", 2026, "https://img/cover").getImageUrl())
                .isEqualTo("https://img/cover");
        assertThat(AlbumEntity.create("A", "a", 2026).getImageUrl()).isNull();
    }

    @Test
    void 커버_이미지가_비어_있을_때만_채우고_기존_값은_덮지_않는다() {
        AlbumEntity empty = AlbumEntity.create("A", "a", 2026);
        empty.fillImageUrlIfMissing("NO_IMAGE");
        assertThat(empty.getImageUrl()).isNull();
        empty.fillImageUrlIfMissing("https://img/new");
        assertThat(empty.getImageUrl()).isEqualTo("https://img/new");

        AlbumEntity filled = AlbumEntity.create("A", "a", 2026, "https://img/old");
        filled.fillImageUrlIfMissing("https://img/new");
        assertThat(filled.getImageUrl()).isEqualTo("https://img/old");
    }
}
