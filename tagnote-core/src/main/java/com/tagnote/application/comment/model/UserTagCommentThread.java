package com.tagnote.application.comment.model;

/*
 * 최상위 댓글과 게시 상태 대댓글 수. 대댓글 본문은 대댓글 목록 API로 페이지 조회한다.
 */
public record UserTagCommentThread(UserTagCommentView comment, long replyCount) {
}
