package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;

/*
 * 태그 카드 미리보기 한 칸. imageUrl은 Track이면 소속 Album 커버, Artist면 아티스트 이미지이며 없으면 null이다. Artist의 title은 아티스트명이다.
 */
public record CollectionPreviewRow(Long userTagId, SavedCatalogSubjectType subjectType, String spotifyId,
                                   String title, String imageUrl) {
}
