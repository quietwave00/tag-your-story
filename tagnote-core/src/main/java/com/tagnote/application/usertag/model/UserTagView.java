package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.UserTagVisibility;

public record UserTagView(long userTagId, String name, UserTagVisibility visibility) {
}
