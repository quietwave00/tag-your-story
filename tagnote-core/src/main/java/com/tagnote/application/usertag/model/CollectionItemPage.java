package com.tagnote.application.usertag.model;

import java.util.List;

public record CollectionItemPage(CollectionDetail tag, List<CollectionItem> items, long totalCount) {

    public CollectionItemPage {
        items = List.copyOf(items);
    }
}
