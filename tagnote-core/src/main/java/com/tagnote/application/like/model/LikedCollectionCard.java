package com.tagnote.application.like.model;

import com.tagnote.application.usertag.model.CollectionPreviewItem;

import java.time.LocalDateTime;
import java.util.List;

/*
 * 내가 좋아요한 PUBLIC 컬렉션 카드. 카탈로그별 카드(CollectionCard)와 같은 태그 정보·미리보기를 쓰고,
 * 카탈로그 문맥이 없으므로 memo·savedAt 대신 좋아요한 시각(likedAt)을 준다.
 */
public record LikedCollectionCard(long userTagId, String name, String ownerNickname, long itemCount, long likeCount,
                                  LocalDateTime likedAt, List<CollectionPreviewItem> previewItems) {

    public LikedCollectionCard {
        previewItems = List.copyOf(previewItems);
    }
}
