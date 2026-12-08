package com.tagnote.application.usertag.model;

import java.util.List;

public record CollectionCardPage(List<CollectionCard> collections, long totalCount) {

    public CollectionCardPage {
        collections = List.copyOf(collections);
    }
}
