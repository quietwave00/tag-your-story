package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.SavedUserTag;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class SaveUserTagItemResponse {

    @Schema(description = "저장 카탈로그 ID. 메모 수정·태그에서 제거에 사용")
    private Long savedCatalogId;

    @Schema(description = "저장 후 현재 메모", nullable = true)
    private String memo;

    @Schema(description = "요청한 태그별 결과. userTagIds 순서 다음 newUserTags 순서, 같은 태그는 한 번만")
    private List<SavedUserTagResponse> userTags;

    public static SaveUserTagItemResponse from(UserTagItemSaveResult result) {
        return builder()
                .savedCatalogId(result.savedCatalogId())
                .memo(result.memo())
                .userTags(result.userTags().stream().map(SavedUserTagResponse::from).toList())
                .build();
    }

    @Getter
    @Builder
    public static class SavedUserTagResponse {
        private Long userTagId;
        private String name;
        @Schema(allowableValues = {"PUBLIC", "PRIVATE"})
        private String visibility;
        @Schema(description = "CREATED: 이번 요청으로 연결됨, ALREADY_SAVED: 이미 연결되어 있었음",
                allowableValues = {"CREATED", "ALREADY_SAVED"})
        private String result;

        static SavedUserTagResponse from(SavedUserTag tag) {
            return builder()
                    .userTagId(tag.userTagId())
                    .name(tag.name())
                    .visibility(tag.visibility().name())
                    .result(tag.result().name())
                    .build();
        }
    }
}
