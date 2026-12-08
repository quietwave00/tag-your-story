package com.tagnote.api.domain.comment.dto.response;

import com.tagnote.application.comment.model.UserTagCommentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(name = "UserTagComment")
public record UserTagCommentResponse(
        @Schema(description = "댓글 ID. 수정·삭제 API의 commentId") long commentId,
        @Schema(description = "대댓글의 부모 댓글 ID. 최상위 댓글이면 null", nullable = true) Long parentId,
        @Schema(description = "작성자의 현재 표시 이름. 탈퇴 계정은 '탈퇴한 사용자'") String nickname,
        @Schema(description = "댓글 본문") String content,
        @Schema(description = "작성 시각") LocalDateTime createdAt,
        @Schema(description = "마지막 수정 시각. 수정하지 않았으면 createdAt과 같다") LocalDateTime updatedAt,
        @Schema(description = "조회자가 작성자인지. 수정·삭제 버튼 표시에 사용. 비로그인은 false") boolean mine) {

    public static UserTagCommentResponse from(UserTagCommentView view) {
        return new UserTagCommentResponse(view.commentId(), view.parentId(), view.nickname(), view.content(),
                view.createdAt(), view.updatedAt(), view.mine());
    }
}
