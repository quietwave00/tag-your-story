package com.tagnote.application.catalog.importer.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class SpotifyTrackMetadata {

    private final String spotifyTrackId;
    private final String title;
    private final String isrc;
    private final Integer durationMs;
    private final List<SpotifyArtistMetadata> trackArtists;
    private final String spotifyAlbumId;
    private final String albumTitle;
    private final Integer releaseYear;
    private final List<SpotifyArtistMetadata> albumArtists;
    /*
     * 소속 Album의 Spotify 대표 커버 이미지. 없으면 null이다.
     */
    private final String albumImageUrl;

    public static SpotifyTrackMetadata of(
            String spotifyTrackId,
            String title,
            String isrc,
            Integer durationMs,
            List<SpotifyArtistMetadata> trackArtists,
            String spotifyAlbumId,
            String albumTitle,
            Integer releaseYear,
            List<SpotifyArtistMetadata> albumArtists
    ) {
        return of(spotifyTrackId, title, isrc, durationMs, trackArtists, spotifyAlbumId, albumTitle, releaseYear,
                albumArtists, null);
    }

    public static SpotifyTrackMetadata of(
            String spotifyTrackId,
            String title,
            String isrc,
            Integer durationMs,
            List<SpotifyArtistMetadata> trackArtists,
            String spotifyAlbumId,
            String albumTitle,
            Integer releaseYear,
            List<SpotifyArtistMetadata> albumArtists,
            String albumImageUrl
    ) {
        return SpotifyTrackMetadata.builder()
                .spotifyTrackId(spotifyTrackId)
                .title(title)
                .isrc(isrc)
                .durationMs(durationMs)
                .trackArtists(List.copyOf(trackArtists))
                .spotifyAlbumId(spotifyAlbumId)
                .albumTitle(albumTitle)
                .releaseYear(releaseYear)
                .albumArtists(List.copyOf(albumArtists))
                .albumImageUrl(albumImageUrl)
                .build();
    }
}
