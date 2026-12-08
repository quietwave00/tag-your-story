package com.tagnote.application.usertag.model;

import java.util.List;
import java.util.Map;

/*
 * 태그 카드에 공통으로 쓰는 태그별 항목 수와 미리보기(최신 저장순 최대 4개).
 */
public record CollectionSummaries(Map<Long, Long> itemCounts, Map<Long, List<CollectionPreviewItem>> previews) {

    public CollectionSummaries {
        itemCounts = Map.copyOf(itemCounts);
        previews = Map.copyOf(previews);
    }

    public long itemCount(long userTagId) {
        return itemCounts.getOrDefault(userTagId, 0L);
    }

    public List<CollectionPreviewItem> previewItems(long userTagId) {
        return previews.getOrDefault(userTagId, List.of());
    }
}
