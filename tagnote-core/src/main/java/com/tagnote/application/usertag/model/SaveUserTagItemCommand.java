package com.tagnote.application.usertag.model;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.service.UserTagSpec;

import java.util.List;
import java.util.Objects;

/*
 * 카탈로그를 내 태그 여러 개에 저장하는 요청. memo가 null이면 기존 메모를 유지한다.
 */
public record SaveUserTagItemCommand(
        Long userId,
        SavedCatalogSubjectType subjectType,
        String spotifyId,
        String memo,
        List<Long> userTagIds,
        List<UserTagSpec> newUserTags
) {

    public SaveUserTagItemCommand {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(subjectType, "Subject type must not be null");
        if (spotifyId == null || spotifyId.isBlank()) {
            throw new IllegalArgumentException("Spotify id must not be blank");
        }
        userTagIds = userTagIds == null ? List.of() : List.copyOf(userTagIds);
        newUserTags = newUserTags == null ? List.of() : List.copyOf(newUserTags);
        if (userTagIds.isEmpty() && newUserTags.isEmpty()) {
            throw new IllegalArgumentException("At least one user tag must be given");
        }
    }
}
