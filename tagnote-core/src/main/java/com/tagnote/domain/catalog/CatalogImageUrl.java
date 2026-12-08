package com.tagnote.domain.catalog;

/*
 * Catalog 대표 이미지 URL 저장 규칙(Album 커버, Artist 이미지 공통).
 * 빈 값, Spotify의 NO_IMAGE 표식, 컬럼 길이를 넘는 값은 이미지 없음(null)으로 저장한다.
 * 이미지는 부가 정보이므로 저장을 실패시키지 않는다.
 */
public final class CatalogImageUrl {

    public static final int MAX_LENGTH = 1000;
    private static final String SPOTIFY_NO_IMAGE = "NO_IMAGE";

    private CatalogImageUrl() {
    }

    public static String normalize(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank() || SPOTIFY_NO_IMAGE.equals(imageUrl)
                || imageUrl.length() > MAX_LENGTH) {
            return null;
        }
        return imageUrl;
    }
}
