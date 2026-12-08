package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.application.catalog.importer.CatalogTrackReadService;
import com.tagnote.application.catalog.importer.CatalogExternalIdentityWriteService;
import com.tagnote.application.catalog.importer.CatalogAlbumWriteService;
import com.tagnote.application.catalog.importer.CatalogWriteService;
import com.tagnote.application.enrichment.model.CatalogExternalIdentityMatch;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.catalog.importer.model.SpotifyAlbumMetadata;
import com.tagnote.application.catalog.importer.model.SpotifyArtistMetadata;
import com.tagnote.application.catalog.importer.model.SpotifyTrackMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ContextConfiguration(classes = CatalogJpaTestConfiguration.class)
@Import({
        CatalogWriteService.class,
        CatalogAlbumWriteService.class,
        CatalogTrackReadService.class,
        CatalogExternalIdentityWriteService.class,
        HibernateCatalogConflictTranslator.class
})
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CatalogJpaRepositoryTest {

    @Autowired
    private CatalogWriteService catalogWriteService;

    @Autowired
    private CatalogAlbumWriteService catalogAlbumWriteService;

    @Autowired
    private CatalogTrackReadService catalogTrackReadService;

    @Autowired
    private CatalogExternalIdentityWriteService externalIdentityWriteService;

    @Autowired
    private ArtistJpaRepository artistRepository;

    @Autowired
    private AlbumJpaRepository albumRepository;

    @Autowired
    private TrackJpaRepository trackRepository;

    @Autowired
    private AlbumArtistJpaRepository albumArtistRepository;

    @Autowired
    private TrackArtistJpaRepository trackArtistRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void 전체_Artist_credit을_순서대로_저장한다() {
        SpotifyTrackMetadata metadata = metadata("track-1");

        ImportedTrack created = catalogWriteService.create(metadata);

        assertThat(created.getCatalogTrackId()).isNotNull();
        assertThat(created.getArtists())
                .extracting(artist -> artist.getSpotifyArtistId() + ":" + artist.getPosition())
                .containsExactly("artist-a:0", "artist-b:1");
        assertThat(created.getAlbum().getArtists())
                .extracting(artist -> artist.getSpotifyArtistId() + ":" + artist.getPosition())
                .containsExactly("album-artist:0");

        assertThat(artistRepository.count()).isEqualTo(3);
        assertThat(albumRepository.count()).isEqualTo(1);
        assertThat(trackRepository.count()).isEqualTo(1);
        assertThat(albumArtistRepository.count()).isEqualTo(1);
        assertThat(trackArtistRepository.count()).isEqualTo(2);

        ImportedTrack imported = catalogTrackReadService.getBySpotifyId("track-1");
        assertThat(imported.getArtists())
                .extracting(artist -> artist.getSpotifyArtistId() + ":" + artist.getPosition())
                .containsExactly("artist-a:0", "artist-b:1");
        assertThat(imported.getAlbum().getArtists())
                .extracting(artist -> artist.getSpotifyArtistId() + ":" + artist.getPosition())
                .containsExactly("album-artist:0");
    }

    @Test
    void 서로_다른_Track이_같은_Album과_Artist를_재사용한다() {
        catalogWriteService.create(metadata("track-1"));
        ImportedTrack second = catalogWriteService.create(metadataWithAlbumArtist(
                "track-2",
                SpotifyArtistMetadata.of("ignored-new-album-artist", "Not Canonical", 0)
        ));

        assertThat(artistRepository.count()).isEqualTo(3);
        assertThat(albumRepository.count()).isEqualTo(1);
        assertThat(trackRepository.count()).isEqualTo(2);
        assertThat(albumArtistRepository.count()).isEqualTo(1);
        assertThat(trackArtistRepository.count()).isEqualTo(4);
        assertThat(second.getAlbum().getArtists())
                .extracting(artist -> artist.getSpotifyArtistId() + ":" + artist.getPosition())
                .containsExactly("album-artist:0");
    }

    @Test
    void accepted_MusicBrainz_Recording_ID를_Track에_멱등하게_저장한다() {
        catalogWriteService.create(metadata("track-1"));
        ImportedTrack imported = catalogTrackReadService.getBySpotifyId("track-1");
        CatalogExternalIdentityMatch match = new CatalogExternalIdentityMatch("recording-1");

        externalIdentityWriteService.attach(
                imported.getCatalogTrackId(),
                new CatalogExternalIdentityMatch("recording-1")
        );
        externalIdentityWriteService.attach(imported.getCatalogTrackId(), match);
        externalIdentityWriteService.attach(imported.getCatalogTrackId(), match);

        ImportedTrack reloaded = catalogTrackReadService.getBySpotifyId("track-1");
        assertThat(reloaded.getMusicBrainzRecordingId()).isEqualTo("recording-1");
    }

    @Test
    void Album_커버는_생성시_저장하고_기존_Album은_비어_있을_때만_채운다() {
        catalogWriteService.create(metadataWithImage("track-1", null));
        flushAndClear();
        assertThat(albumRepository.findBySpotifyId("album-1").orElseThrow().getImageUrl()).isNull();

        catalogWriteService.create(metadataWithImage("track-2", "https://img/first"));
        flushAndClear();
        assertThat(albumRepository.findBySpotifyId("album-1").orElseThrow().getImageUrl())
                .isEqualTo("https://img/first");

        catalogWriteService.create(metadataWithImage("track-3", "https://img/second"));
        flushAndClear();
        assertThat(albumRepository.findBySpotifyId("album-1").orElseThrow().getImageUrl())
                .isEqualTo("https://img/first");
    }

    @Test
    void Album_import는_Spotify_커버를_저장하고_NO_IMAGE는_null로_저장한다() {
        catalogAlbumWriteService.create(new SpotifyAlbumMetadata("album-cover", "Album", 2024,
                List.of(SpotifyArtistMetadata.of("album-artist", "Album Artist", 0)), "https://img/album"));
        catalogAlbumWriteService.create(new SpotifyAlbumMetadata("album-none", "Album", 2024,
                List.of(SpotifyArtistMetadata.of("album-artist", "Album Artist", 0)), "NO_IMAGE"));
        flushAndClear();

        assertThat(albumRepository.findBySpotifyId("album-cover").orElseThrow().getImageUrl())
                .isEqualTo("https://img/album");
        assertThat(albumRepository.findBySpotifyId("album-none").orElseThrow().getImageUrl()).isNull();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private SpotifyTrackMetadata metadataWithImage(String trackId, String albumImageUrl) {
        return SpotifyTrackMetadata.of(
                trackId,
                "title",
                null,
                240_000,
                List.of(SpotifyArtistMetadata.of("artist-a", "A", 0)),
                "album-1",
                "album",
                2024,
                List.of(SpotifyArtistMetadata.of("album-artist", "Album Artist", 0)),
                albumImageUrl
        );
    }

    private SpotifyTrackMetadata metadata(String trackId) {
        return metadataWithAlbumArtist(
                trackId,
                SpotifyArtistMetadata.of("album-artist", "Album Artist", 0)
        );
    }

    private SpotifyTrackMetadata metadataWithAlbumArtist(
            String trackId,
            SpotifyArtistMetadata albumArtist
    ) {
        return SpotifyTrackMetadata.of(
                trackId,
                "title",
                "ISRC",
                240_000,
                List.of(
                        SpotifyArtistMetadata.of("artist-a", "A", 0),
                        SpotifyArtistMetadata.of("artist-b", "B", 1)
                ),
                "album-1",
                "album",
                2024,
                List.of(albumArtist)
        );
    }
}
