package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.UserTagVisibility;

/*
 * saved는 대상 카탈로그를 함께 조회한 경우에만 값이 있고, 그 외에는 null이다.
 */
public record MyUserTag(long userTagId, String name, UserTagVisibility visibility, long itemCount, Boolean saved) {
}
