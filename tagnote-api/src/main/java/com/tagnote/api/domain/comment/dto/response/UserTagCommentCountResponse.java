package com.tagnote.api.domain.comment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record UserTagCommentCountResponse(
        @Schema(description = "화면에 보이는 댓글 수: 게시 상태 최상위 댓글 + 부모가 게시 상태인 게시 상태 대댓글") long count) {
}
