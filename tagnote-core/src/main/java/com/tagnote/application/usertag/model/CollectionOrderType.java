package com.tagnote.application.usertag.model;

/*
 * 카탈로그별 공개 컬렉션 목록 정렬(COLLECTION-003).
 * SAVED_AT: 그 태그에 저장된 시각 desc(기본). LIKE: 태그 좋아요 수 desc, 동률은 SAVED_AT 순서.
 */
public enum CollectionOrderType {
    SAVED_AT,
    LIKE
}
