package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.UserTagVisibility;

/*
 * 컬렉션(태그) 정보. mine은 조회자가 태그 소유자인지이며 비로그인은 false다.
 * likeCount는 공개 좋아요 수이며 PRIVATE 태그는 좋아요를 숨기므로 0이다(ADR-040).
 */
public record CollectionDetail(long userTagId, String name, UserTagVisibility visibility, String ownerNickname,
                               long itemCount, long likeCount, boolean mine) {
}
