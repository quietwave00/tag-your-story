package com.tagnote.api.domain.usertag.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SaveUserTagItemRequest {

    @NotNull(message = "subjectType은 필수입니다.")
    @Schema(description = "저장 대상 Catalog 종류", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"TRACK", "ALBUM", "ARTIST"})
    private SavedCatalogSubjectType subjectType;

    @NotBlank(message = "spotifyId는 비어 있을 수 없습니다.")
    @Schema(description = "대상 Spotify Track ID, Album ID 또는 Artist ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String spotifyId;

    @Size(max = SavedCatalogEntity.MAX_MEMO_LENGTH, message = "memo는 500자 이하여야 합니다.")
    @Schema(description = "카탈로그 메모(사용자당 카탈로그 1개, 최대 500자). null/미전달이면 기존 메모 유지, "
            + "빈 문자열이면 메모 삭제. 그 외 입력은 변형하지 않는다.", nullable = true, maxLength = 500)
    private String memo;

    @Schema(description = "저장할 내 기존 태그 ID 목록. newUserTags와 합쳐 최소 1개", nullable = true)
    private List<@NotNull(message = "userTagIds에 null을 넣을 수 없습니다.")
            @Positive(message = "userTagIds는 양수여야 합니다.") Long> userTagIds;

    @Valid
    @Schema(description = "새로 만들 태그(이미 같은 이름의 내 태그가 있으면 재사용하고 visibility는 바꾸지 않는다). "
            + "userTagIds와 합쳐 최소 1개", nullable = true)
    private List<@NotNull(message = "newUserTags에 null을 넣을 수 없습니다.") NewUserTagRequest> newUserTags;

    public SaveUserTagItemCommand toCommand(Long userId) {
        return new SaveUserTagItemCommand(
                userId,
                subjectType,
                spotifyId,
                memo,
                userTagIds,
                newUserTags == null ? null : newUserTags.stream().map(NewUserTagRequest::toSpec).toList()
        );
    }

    @JsonIgnore
    @AssertTrue(message = "userTagIds 또는 newUserTags 중 하나 이상 입력해야 합니다.")
    public boolean isTargetPresent() {
        return (userTagIds != null && !userTagIds.isEmpty()) || (newUserTags != null && !newUserTags.isEmpty());
    }
}
