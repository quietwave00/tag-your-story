package com.tagnote.application.comment.model;

import java.util.List;

public record UserTagCommentPage(List<UserTagCommentThread> comments, long totalCount) {

    public UserTagCommentPage {
        comments = List.copyOf(comments);
    }
}
