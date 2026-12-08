package com.tagnote.api.domain.comment.dto.request;

import com.tagnote.core.domain.comment.UserTagCommentEntity;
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
public class UpdateUserTagCommentRequest {

    @NotBlank(message = "댓글 content는 비어 있을 수 없습니다.")
    @Size(max = UserTagCommentEntity.MAX_CONTENT_LENGTH, message = "댓글 content는 255자 이하여야 합니다.")
    @Schema(description = "새 댓글 본문. 공백만 입력할 수 없음. 최대 255자", requiredMode = Schema.RequiredMode.REQUIRED,
            maxLength = 255)
    private String content;
}
