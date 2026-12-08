package com.tagnote.infrastructure.external.spotify;

import com.tagnote.infrastructure.external.spotify.dto.SpotifyJson;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SpotifyAlbumMetadataAdapterTest {
    @Test
    void album_import_preserves_unique_artist_credit_order_and_year() {
        com.tagnote.infrastructure.external.spotify.SpotifyHttpClient client = mock(SpotifyHttpClient.class);
        com.tagnote.infrastructure.external.spotify.dto.SpotifyJson.Album album = SpotifyFixtures.read("""
                {"id":"al","name":"Album","release_date":"2024-03-15",
                "artists":[{"id":"a","name":"A"},{"id":"a","name":"Other"},{"id":"b","name":"B"}]}
                """, SpotifyJson.Album.class);
        when(client.album("al")).thenReturn(album);
        com.tagnote.application.catalog.importer.model.SpotifyAlbumMetadata result = new SpotifyAlbumMetadataAdapter(client).getAlbum("al");
        assertThat(result.spotifyId()).isEqualTo("al");
        assertThat(result.releaseYear()).isEqualTo(2024);
        assertThat(result.artists()).extracting(a -> a.getSpotifyArtistId() + ":" + a.getPosition())
                .containsExactly("a:0", "b:1");
    }

    @Test
    void 앨범_대표_이미지를_메타데이터에_담고_이미지가_없으면_null이다() {
        SpotifyHttpClient client = mock(SpotifyHttpClient.class);
        when(client.album("al")).thenReturn(SpotifyFixtures.read("""
                {"id":"al","name":"Album","artists":[{"id":"a","name":"A"}],
                 "images":[{"url":"https://img/large"},{"url":"https://img/small"}]}
                """, SpotifyJson.Album.class));
        when(client.album("none")).thenReturn(SpotifyFixtures.read("""
                {"id":"none","name":"Album","artists":[{"id":"a","name":"A"}],"images":[]}
                """, SpotifyJson.Album.class));
        SpotifyAlbumMetadataAdapter adapter = new SpotifyAlbumMetadataAdapter(client);

        assertThat(adapter.getAlbum("al").imageUrl()).isEqualTo("https://img/large");
        assertThat(adapter.getAlbum("none").imageUrl()).isNull();
    }
}
