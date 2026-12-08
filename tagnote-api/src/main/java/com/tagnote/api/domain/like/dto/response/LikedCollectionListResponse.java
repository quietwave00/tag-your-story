package com.tagnote.api.domain.like.dto.response;

import com.tagnote.api.domain.usertag.dto.response.CollectionListResponse;
import com.tagnote.application.like.model.LikedCollectionCard;
import com.tagnote.application.like.model.LikedCollectionPage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

public record LikedCollectionListResponse(
        @Schema(description = "좋아요한 PUBLIC 컬렉션 카드. 좋아요한 시각 desc, 동률은 좋아요 id desc. page size 8")
        List<Card> collections,
        @Schema(description = "좋아요한 PUBLIC 컬렉션 전체 수. PRIVATE으로 바뀐 태그는 제외") long totalCount) {

    public static LikedCollectionListResponse from(LikedCollectionPage page) {
        return new LikedCollectionListResponse(page.collections().stream().map(Card::from).toList(), page.totalCount());
    }

    /*
     * 카탈로그별 컬렉션 카드(CollectionCard)와 같은 태그 정보·미리보기를 쓰고, 카탈로그 문맥이 없으므로
     * memo·savedAt 대신 likedAt을 준다.
     */
    @Schema(name = "LikedCollectionCard")
    public record Card(
            @Schema(description = "태그 ID. 컬렉션 상세 GET /api/user-tags/{userTagId}에 사용") long userTagId,
            @Schema(description = "태그 이름") String name,
            @Schema(description = "소유자 표시 이름. 탈퇴 계정은 '탈퇴한 사용자'") String ownerNickname,
            @Schema(description = "태그에 담긴 전체 항목 수") long itemCount,
            @Schema(description = "태그 좋아요 수") long likeCount,
            @Schema(description = "내가 좋아요한 시각") LocalDateTime likedAt,
            @Schema(description = "태그의 최신 저장순 최대 4개 항목. 카탈로그별 컬렉션 카드와 같은 렌더링 규칙")
            List<CollectionListResponse.PreviewItem> previewItems) {

        static Card from(LikedCollectionCard card) {
            return new Card(card.userTagId(), card.name(), card.ownerNickname(), card.itemCount(), card.likeCount(),
                    card.likedAt(), card.previewItems().stream().map(CollectionListResponse.PreviewItem::from).toList());
        }
    }
}
