package com.tagnote.api.domain.usertag.dto.request;

import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.service.UserTagSpec;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NewUserTagRequest {

    @NotBlank(message = "태그 이름은 비어 있을 수 없습니다.")
    @Size(max = 255, message = "태그 이름은 255자 이하여야 합니다.")
    @Schema(description = "태그 이름. 변형 없이 exact-name으로 저장·재사용한다", requiredMode = Schema.RequiredMode.REQUIRED,
            maxLength = 255)
    private String name;

    @Schema(description = "신규 생성 시 공개 범위. 미전달이면 PUBLIC. 기존 태그 재사용 시 무시", nullable = true,
            allowableValues = {"PUBLIC", "PRIVATE"})
    private UserTagVisibility visibility;

    public UserTagSpec toSpec() {
        return new UserTagSpec(name, visibility);
    }
}
