package com.tagnote.api.domain.comment.dto.response;

import com.tagnote.application.comment.model.UserTagCommentPage;
import com.tagnote.application.comment.model.UserTagCommentThread;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record UserTagCommentListResponse(
        @Schema(description = "게시 상태 최상위 댓글. 작성 시각 desc, 동률은 id desc. page size 20") List<CommentThread> comments,
        @Schema(description = "게시 상태 최상위 댓글 전체 수") long totalCount) {

    public static UserTagCommentListResponse from(UserTagCommentPage page) {
        return new UserTagCommentListResponse(page.comments().stream().map(CommentThread::from).toList(), page.totalCount());
    }

    @Schema(name = "UserTagCommentThread")
    public record CommentThread(
            @Schema(description = "최상위 댓글") UserTagCommentResponse comment,
            @Schema(description = "게시 상태 대댓글 수. 본문은 대댓글 목록 API로 조회") long replyCount) {

        static CommentThread from(UserTagCommentThread thread) {
            return new CommentThread(UserTagCommentResponse.from(thread.comment()), thread.replyCount());
        }
    }
}
