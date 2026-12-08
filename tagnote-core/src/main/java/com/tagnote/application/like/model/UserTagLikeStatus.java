package com.tagnote.application.like.model;

/*
 * 조회자의 태그 좋아요 여부와 태그의 좋아요 수.
 */
public record UserTagLikeStatus(boolean liked, long likeCount) {
}
