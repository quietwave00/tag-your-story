package com.tagnote.infrastructure.persistence.catalog;

/*
 * Track 또는 Album 내부 ID와 credit 순서의 아티스트 이름.
 */
public record CatalogArtistNameRow(Long subjectId, String artistName) {
}
