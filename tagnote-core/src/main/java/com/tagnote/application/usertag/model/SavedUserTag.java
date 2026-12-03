package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.UserTagVisibility;

public record SavedUserTag(long userTagId, String name, UserTagVisibility visibility, UserTagItemSaveStatus result) {
}
