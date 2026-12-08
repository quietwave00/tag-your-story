package com.tagnote.domain.catalog.artist;

import com.tagnote.domain.catalog.CatalogImageUrl;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ArtistEntityTest {

    @Test
    void credit으로_만든_Artist는_이미지가_없다() {
        ArtistEntity artist = ArtistEntity.create("A", "a");

        assertThat(artist.getImageUrl()).isNull();
        assertThat(artist.hasImage()).isFalse();
    }

    @Test
    void 이미지의_빈값과_NO_IMAGE와_길이초과는_null로_저장한다() {
        assertThat(ArtistEntity.create("A", "a", null).getImageUrl()).isNull();
        assertThat(ArtistEntity.create("A", "a", " ").getImageUrl()).isNull();
        assertThat(ArtistEntity.create("A", "a", "NO_IMAGE").getImageUrl()).isNull();
        assertThat(ArtistEntity.create("A", "a", "x".repeat(CatalogImageUrl.MAX_LENGTH + 1)).getImageUrl())
                .isNull();
        assertThat(ArtistEntity.create("A", "a", "https://img/artist").getImageUrl())
                .isEqualTo("https://img/artist");
        assertThat(ArtistEntity.create("A", "a", "https://img/artist").hasImage()).isTrue();
    }

    @Test
    void 이미지가_비어_있을_때만_채우고_기존_값은_덮지_않는다() {
        ArtistEntity empty = ArtistEntity.create("A", "a");
        empty.fillImageUrlIfMissing("NO_IMAGE");
        assertThat(empty.getImageUrl()).isNull();
        empty.fillImageUrlIfMissing("https://img/new");
        assertThat(empty.getImageUrl()).isEqualTo("https://img/new");

        ArtistEntity filled = ArtistEntity.create("A", "a", "https://img/old");
        filled.fillImageUrlIfMissing("https://img/new");
        assertThat(filled.getImageUrl()).isEqualTo("https://img/old");
    }
}
