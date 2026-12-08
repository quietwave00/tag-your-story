package com.tagnote.infrastructure.external.spotify;

import com.tagnote.infrastructure.external.spotify.dto.SpotifyJson.Image;

/*
 * Spotify 이미지 배열에서 대표 이미지(첫 번째)를 고르는 규칙. 대표 이미지가 없으면 null이다.
 */
final class SpotifyImages {

    private SpotifyImages() {
    }

    static String firstUrl(Image[] images) {
        return images == null || images.length == 0 || images[0] == null ? null : images[0].getUrl();
    }
}
