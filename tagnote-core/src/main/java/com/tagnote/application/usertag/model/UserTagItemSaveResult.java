package com.tagnote.application.usertag.model;

import java.util.List;

public record UserTagItemSaveResult(long savedCatalogId, String memo, List<SavedUserTag> userTags) {

    public UserTagItemSaveResult {
        userTags = List.copyOf(userTags);
    }
}
