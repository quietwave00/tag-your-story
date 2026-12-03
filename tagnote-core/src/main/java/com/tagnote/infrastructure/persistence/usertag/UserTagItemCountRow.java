package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.UserTagVisibility;

public record UserTagItemCountRow(Long userTagId, String name, UserTagVisibility visibility, Long itemCount) {
}
