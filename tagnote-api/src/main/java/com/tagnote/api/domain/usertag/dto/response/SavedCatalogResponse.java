package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.SavedCatalogView;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class SavedCatalogResponse {

    private Long savedCatalogId;

    @Schema(description = "카탈로그 메모. 이 카탈로그가 담긴 모든 태그에 공통", nullable = true)
    private String memo;

    public static SavedCatalogResponse from(SavedCatalogView view) {
        return builder()
                .savedCatalogId(view.savedCatalogId())
                .memo(view.memo())
                .build();
    }
}
