package com.tagnote.api.domain.like.dto.response;

import com.tagnote.application.like.model.UserTagLikeStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record UserTagLikeResponse(
        @Schema(description = "현재 사용자의 좋아요 여부") boolean liked,
        @Schema(description = "태그의 좋아요 수") long likeCount) {

    public static UserTagLikeResponse from(UserTagLikeStatus status) {
        return new UserTagLikeResponse(status.liked(), status.likeCount());
    }
}
