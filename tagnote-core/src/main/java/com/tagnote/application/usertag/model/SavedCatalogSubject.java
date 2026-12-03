package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;

import java.util.Objects;

/*
 * selection으로 확보한 저장 대상 Catalog 내부 PK.
 */
public record SavedCatalogSubject(SavedCatalogSubjectType type, long catalogId) {

    public SavedCatalogSubject {
        Objects.requireNonNull(type, "Saved catalog subject type must not be null");
        if (catalogId <= 0) {
            throw new IllegalArgumentException("Saved catalog subject catalog id must be positive");
        }
    }
}
