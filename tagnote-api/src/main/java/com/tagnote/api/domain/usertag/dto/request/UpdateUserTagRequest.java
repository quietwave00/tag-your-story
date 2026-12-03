package com.tagnote.api.domain.usertag.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tagnote.application.usertag.model.UpdateUserTagCommand;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserTagRequest {

    @Size(max = 255, message = "태그 이름은 255자 이하여야 합니다.")
    @Schema(description = "새 태그 이름. 미전달이면 유지. 공백만 있는 이름은 거부하며 입력은 변형하지 않는다",
            nullable = true, maxLength = 255)
    private String name;

    @Schema(description = "새 공개 범위. 미전달이면 유지", nullable = true, allowableValues = {"PUBLIC", "PRIVATE"})
    private UserTagVisibility visibility;

    public UpdateUserTagCommand toCommand(Long userId, Long userTagId) {
        return new UpdateUserTagCommand(userId, userTagId, name, visibility);
    }

    @JsonIgnore
    @AssertTrue(message = "name 또는 visibility 중 하나 이상 입력해야 합니다.")
    public boolean isChangePresent() {
        return name != null || visibility != null;
    }

    @JsonIgnore
    @AssertTrue(message = "태그 이름은 비어 있을 수 없습니다.")
    public boolean isNameValid() {
        return name == null || !name.isBlank();
    }
}
