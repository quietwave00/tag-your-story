package com.tagnote.application.usertag.model;

import java.time.LocalDateTime;
import java.util.List;

/*
 * 카탈로그가 저장된 공개 태그 카드. memo는 그 태그 소유자의 이 카탈로그 메모이고, savedAt은 이 태그에 저장된 시각이다.
 * previewItems는 태그의 최신 저장순 최대 4개다. likeCount는 태그 좋아요 수다(COLLECTION-003).
 */
public record CollectionCard(long userTagId, String name, String ownerNickname, long itemCount, long likeCount,
                             String memo, LocalDateTime savedAt, List<CollectionPreviewItem> previewItems) {

    public CollectionCard {
        previewItems = List.copyOf(previewItems);
    }
}
