package com.tagnote.application.usertag.model;

import java.util.List;

/*
 * savedCatalog는 대상 카탈로그를 이미 저장한 경우에만 값이 있다.
 */
public record MyUserTags(List<MyUserTag> userTags, SavedCatalogView savedCatalog) {

    public MyUserTags {
        userTags = List.copyOf(userTags);
    }
}
