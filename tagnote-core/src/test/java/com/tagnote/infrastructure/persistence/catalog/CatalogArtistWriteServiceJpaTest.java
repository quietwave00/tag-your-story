package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.application.catalog.importer.CatalogArtistWriteService;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateException;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateTarget;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/*
 * Artist 최소 import의 쓰기 트랜잭션(COLLECTION-005). 각 호출이 자기 트랜잭션에서 커밋되도록 테스트 트랜잭션을 쓰지 않는다.
 */
@DataJpaTest
@ContextConfiguration(classes = CatalogJpaTestConfiguration.class)
@Import({CatalogArtistWriteService.class, HibernateCatalogConflictTranslator.class})
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CatalogArtistWriteServiceJpaTest {

    @Autowired
    private CatalogArtistWriteService writer;

    @Autowired
    private ArtistJpaRepository artistRepository;

    @AfterEach
    void cleanUpCommittedRows() {
        artistRepository.deleteAllInBatch();
    }

    @Test
    void Artist를_이름과_이미지로_만들고_Spotify_ID로_다시_찾는다() {
        long artistId = writer.create("artist-1", "Artist", "https://img/artist");

        ArtistEntity found = artistRepository.findBySpotifyId("artist-1").orElseThrow();
        assertThat(found.getArtistId()).isEqualTo(artistId);
        assertThat(found.getName()).isEqualTo("Artist");
        assertThat(found.getImageUrl()).isEqualTo("https://img/artist");
        assertThat(artistRepository.findBySpotifyId("missing")).isEmpty();
    }

    @Test
    void 같은_Spotify_ID의_Artist를_다시_만들면_ARTIST_중복으로_바꿔_던지고_기존_행을_유지한다() {
        long artistId = writer.create("artist-1", "Artist", null);

        assertThatThrownBy(() -> writer.create("artist-1", "Artist", "https://img/artist"))
                .isInstanceOf(CatalogDuplicateException.class)
                .extracting(e -> ((CatalogDuplicateException) e).getTarget())
                .isEqualTo(CatalogDuplicateTarget.ARTIST);
        assertThat(artistRepository.count()).isEqualTo(1L);
        assertThat(artistRepository.findById(artistId).orElseThrow().getImageUrl()).isNull();
    }

    @Test
    void 이미지는_비어_있을_때만_채운다() {
        long empty = writer.create("artist-1", "Empty", null);
        long filled = writer.create("artist-2", "Filled", "https://img/old");

        writer.fillImageUrlIfMissing(empty, "https://img/new");
        writer.fillImageUrlIfMissing(filled, "https://img/new");

        assertThat(artistRepository.findById(empty).orElseThrow().getImageUrl()).isEqualTo("https://img/new");
        assertThat(artistRepository.findById(filled).orElseThrow().getImageUrl()).isEqualTo("https://img/old");
    }
}
