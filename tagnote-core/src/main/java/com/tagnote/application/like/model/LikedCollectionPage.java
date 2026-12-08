package com.tagnote.application.like.model;

import java.util.List;

public record LikedCollectionPage(List<LikedCollectionCard> collections, long totalCount) {

    public LikedCollectionPage {
        collections = List.copyOf(collections);
    }
}
