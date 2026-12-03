package com.tagnote.core.domain.usertag.service;

import com.tagnote.core.domain.usertag.UserTagVisibility;

/*
 * find-or-create 대상 UserTag 이름과 신규 생성 시 visibility. visibility가 없으면 PUBLIC이다.
 */
public record UserTagSpec(String name, UserTagVisibility visibility) {

    public UserTagVisibility visibilityOrDefault() {
        return visibility == null ? UserTagVisibility.PUBLIC : visibility;
    }
}
