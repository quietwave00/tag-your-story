package com.tagnote.application.comment.model;

import com.tagnote.core.domain.comment.UserTagCommentEntity;

import java.time.LocalDateTime;
import java.util.Objects;

/*
 * 태그 댓글 한 건. nickname은 작성자의 현재 표시 이름(탈퇴 시 "탈퇴한 사용자", ADR-016)이고,
 * mine은 조회자가 작성자인지다(비로그인은 false).
 */
public record UserTagCommentView(long commentId, Long parentId, String nickname, String content,
                                 LocalDateTime createdAt, LocalDateTime updatedAt, boolean mine) {

    public static UserTagCommentView of(UserTagCommentEntity comment, Long viewerId) {
        UserTagCommentEntity parent = comment.getParent();
        return new UserTagCommentView(
                comment.getUserTagCommentId(),
                parent == null ? null : parent.getUserTagCommentId(),
                comment.getAuthor().getDisplayNickname(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                viewerId != null && Objects.equals(comment.getAuthor().getUserId(), viewerId)
        );
    }
}
