package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;

import java.time.LocalDateTime;
import java.util.List;

/*
 * 컬렉션 상세의 항목. savedAt은 이 태그에 저장된 시각이고, artistNames는 credit 순서다(Artist 항목은 빈 배열이고 title이 아티스트명).
 */
public record CollectionItem(long savedCatalogId, SavedCatalogSubjectType subjectType, String spotifyId,
                             String title, List<String> artistNames, String imageUrl, String memo,
                             LocalDateTime savedAt) {

    public CollectionItem {
        artistNames = List.copyOf(artistNames);
    }
}
