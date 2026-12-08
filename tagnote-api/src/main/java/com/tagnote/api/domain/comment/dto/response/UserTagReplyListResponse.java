package com.tagnote.api.domain.comment.dto.response;

import com.tagnote.application.comment.model.UserTagReplyPage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record UserTagReplyListResponse(
        @Schema(description = "게시 상태 대댓글. 작성 시각 asc, 동률은 id asc. page size 5") List<UserTagCommentResponse> replies,
        @Schema(description = "게시 상태 대댓글 전체 수") long totalCount) {

    public static UserTagReplyListResponse from(UserTagReplyPage page) {
        return new UserTagReplyListResponse(page.replies().stream().map(UserTagCommentResponse::from).toList(),
                page.totalCount());
    }
}
