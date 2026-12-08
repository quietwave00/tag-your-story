package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.CollectionCard;
import com.tagnote.application.usertag.model.CollectionCardPage;
import com.tagnote.application.usertag.model.CollectionPreviewItem;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

public record CollectionListResponse(
        @Schema(description = "이 카탈로그가 저장된 PUBLIC 태그 카드. order-type=SAVED_AT(기본)은 그 태그에 저장된 시각 desc, "
                + "LIKE는 태그 좋아요 수 desc. 동률은 저장 시각 desc, 저장 id desc. page size 8")
        List<Card> collections,
        @Schema(description = "이 카탈로그가 저장된 PUBLIC 태그 전체 수") long totalCount) {

    public static CollectionListResponse from(CollectionCardPage page) {
        return new CollectionListResponse(page.collections().stream().map(Card::from).toList(), page.totalCount());
    }

    @Schema(name = "CollectionCard")
    public record Card(
            @Schema(description = "태그 ID. 컬렉션 상세 GET /api/user-tags/{userTagId}에 사용") long userTagId,
            @Schema(description = "태그 이름") String name,
            @Schema(description = "소유자 표시 이름. 탈퇴 계정은 '탈퇴한 사용자'") String ownerNickname,
            @Schema(description = "태그에 담긴 전체 항목 수") long itemCount,
            @Schema(description = "태그 좋아요 수(COLLECTION-003)") long likeCount,
            @Schema(description = "태그 소유자가 이 카탈로그에 남긴 메모. 메모는 카탈로그 단위라 소유자의 모든 태그에서 같다",
                    nullable = true) String memo,
            @Schema(description = "이 카탈로그가 이 태그에 저장된 시각") LocalDateTime savedAt,
            @Schema(description = "태그의 최신 저장순 최대 4개 항목. 0~4개. 4개 미만이면 빈 칸을 회색으로, "
                    + "1개면 분할 없이 크게 표시(클라이언트 렌더링 규칙)") List<PreviewItem> previewItems) {

        static Card from(CollectionCard card) {
            return new Card(card.userTagId(), card.name(), card.ownerNickname(), card.itemCount(), card.likeCount(),
                    card.memo(), card.savedAt(), card.previewItems().stream().map(PreviewItem::from).toList());
        }
    }

    @Schema(name = "CollectionPreviewItem")
    public record PreviewItem(
            @Schema(allowableValues = {"TRACK", "ALBUM", "ARTIST"}) String subjectType,
            @Schema(description = "Spotify Track ID, Album ID 또는 Artist ID") String spotifyId,
            @Schema(description = "Track 또는 Album 제목. Artist는 아티스트명") String title,
            @Schema(description = "커버 이미지 URL. Track은 소속 Album 커버, Artist는 아티스트 이미지. 없으면 null",
                    nullable = true)
            String imageUrl) {

        public static PreviewItem from(CollectionPreviewItem item) {
            return new PreviewItem(item.subjectType().name(), item.spotifyId(), item.title(), item.imageUrl());
        }
    }
}
