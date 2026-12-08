package com.tagnote.api.domain.usertag.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record CollectionCountResponse(
        @Schema(description = "이 카탈로그가 저장된 PUBLIC 태그 수. Catalog에 없는 카탈로그는 0") long count) {

    public static CollectionCountResponse from(long count) {
        return new CollectionCountResponse(count);
    }
}
