package com.tagnote.infrastructure.persistence.comment;

public record CommentReplyCountRow(Long parentId, Long replyCount) {
}
