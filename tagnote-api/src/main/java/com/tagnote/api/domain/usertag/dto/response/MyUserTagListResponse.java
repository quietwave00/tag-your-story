package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.MyUserTag;
import com.tagnote.application.usertag.model.MyUserTags;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class MyUserTagListResponse {

    @Schema(description = "내 태그 전체(비공개 포함), 최근 생성 순")
    private List<MyUserTagResponse> userTags;

    @Schema(description = "subjectType+spotifyId로 조회했고 이미 저장한 카탈로그일 때만 값이 있다", nullable = true)
    private SavedCatalogResponse savedCatalog;

    public static MyUserTagListResponse from(MyUserTags myUserTags) {
        return builder()
                .userTags(myUserTags.userTags().stream().map(MyUserTagResponse::from).toList())
                .savedCatalog(myUserTags.savedCatalog() == null ? null
                        : SavedCatalogResponse.from(myUserTags.savedCatalog()))
                .build();
    }

    @Getter
    @Builder
    public static class MyUserTagResponse {
        private Long userTagId;
        private String name;
        @Schema(allowableValues = {"PUBLIC", "PRIVATE"})
        private String visibility;
        @Schema(description = "태그에 담긴 저장 카탈로그 수")
        private Long itemCount;
        @Schema(description = "대상 카탈로그가 이 태그에 저장되어 있는지. subjectType+spotifyId 미전달 시 null",
                nullable = true)
        private Boolean saved;

        static MyUserTagResponse from(MyUserTag tag) {
            return builder()
                    .userTagId(tag.userTagId())
                    .name(tag.name())
                    .visibility(tag.visibility().name())
                    .itemCount(tag.itemCount())
                    .saved(tag.saved())
                    .build();
        }
    }
}
