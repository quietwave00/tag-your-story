package com.tagnote.application.comment.model;

import java.util.List;

public record UserTagReplyPage(List<UserTagCommentView> replies, long totalCount) {

    public UserTagReplyPage {
        replies = List.copyOf(replies);
    }
}
