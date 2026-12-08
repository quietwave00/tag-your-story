package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.CollectionDetail;
import com.tagnote.application.usertag.model.CollectionItem;
import com.tagnote.application.usertag.model.CollectionItemPage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

public record CollectionDetailResponse(
        @Schema(description = "컬렉션(태그) 정보") Tag tag,
        @Schema(description = "태그 항목. 이 태그에 저장된 시각 desc, 동률은 저장 id desc. page size 8") List<Item> items,
        @Schema(description = "태그의 전체 항목 수") long totalCount) {

    public static CollectionDetailResponse from(CollectionItemPage page) {
        return new CollectionDetailResponse(Tag.from(page.tag()),
                page.items().stream().map(Item::from).toList(), page.totalCount());
    }

    @Schema(name = "CollectionDetailTag")
    public record Tag(
            long userTagId,
            String name,
            @Schema(allowableValues = {"PUBLIC", "PRIVATE"}, description = "PRIVATE은 소유자 조회에서만 나타난다")
            String visibility,
            @Schema(description = "소유자 표시 이름. 탈퇴 계정은 '탈퇴한 사용자'") String ownerNickname,
            @Schema(description = "태그에 담긴 전체 항목 수") long itemCount,
            @Schema(description = "태그 좋아요 수(COLLECTION-003). PRIVATE 태그는 좋아요를 숨기므로 0") long likeCount,
            @Schema(description = "조회자가 태그 소유자인지. 비로그인은 false") boolean mine) {

        static Tag from(CollectionDetail detail) {
            return new Tag(detail.userTagId(), detail.name(), detail.visibility().name(), detail.ownerNickname(),
                    detail.itemCount(), detail.likeCount(), detail.mine());
        }
    }

    @Schema(name = "CollectionDetailItem")
    public record Item(
            @Schema(description = "저장 카탈로그 ID. 메모 수정·태그에서 제거 API에 사용") long savedCatalogId,
            @Schema(allowableValues = {"TRACK", "ALBUM", "ARTIST"}) String subjectType,
            @Schema(description = "Spotify Track ID, Album ID 또는 Artist ID") String spotifyId,
            @Schema(description = "Track 또는 Album 제목. Artist는 아티스트명") String title,
            @Schema(description = "credit 순서의 아티스트 이름. Artist 항목은 빈 배열") List<String> artistNames,
            @Schema(description = "커버 이미지 URL. Track은 소속 Album 커버, Artist는 아티스트 이미지. 없으면 null",
                    nullable = true)
            String imageUrl,
            @Schema(description = "소유자의 이 카탈로그 메모", nullable = true) String memo,
            @Schema(description = "이 태그에 저장된 시각") LocalDateTime savedAt) {

        static Item from(CollectionItem item) {
            return new Item(item.savedCatalogId(), item.subjectType().name(), item.spotifyId(), item.title(),
                    item.artistNames(), item.imageUrl(), item.memo(), item.savedAt());
        }
    }
}
