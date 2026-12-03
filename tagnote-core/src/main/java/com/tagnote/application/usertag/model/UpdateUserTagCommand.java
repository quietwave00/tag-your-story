package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.UserTagVisibility;

/*
 * null 필드는 변경하지 않는다.
 */
public record UpdateUserTagCommand(Long userId, Long userTagId, String name, UserTagVisibility visibility) {
}
