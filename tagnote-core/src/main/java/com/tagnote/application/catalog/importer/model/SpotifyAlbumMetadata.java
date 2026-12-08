package com.tagnote.application.catalog.importer.model;

import java.util.List;

/*
 * imageUrl은 Spotify 대표 커버 이미지이며 없으면 null이다.
 */
public record SpotifyAlbumMetadata(String spotifyId, String title, Integer releaseYear,
                                   List<SpotifyArtistMetadata> artists, String imageUrl) {
    public SpotifyAlbumMetadata {
        artists = List.copyOf(artists);
    }

    public SpotifyAlbumMetadata(String spotifyId, String title, Integer releaseYear,
                                List<SpotifyArtistMetadata> artists) {
        this(spotifyId, title, releaseYear, artists, null);
    }
}
