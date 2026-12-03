package com.tagnote.api.domain.usertag.dto.request;

import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSavedCatalogMemoRequest {

    @Size(max = SavedCatalogEntity.MAX_MEMO_LENGTH, message = "memo는 500자 이하여야 합니다.")
    @Schema(description = "새 메모(최대 500자). null 또는 빈 문자열이면 메모를 지운다. 이 카탈로그가 담긴 모든 태그에 같은 메모가 보인다",
            nullable = true, maxLength = 500)
    private String memo;
}
