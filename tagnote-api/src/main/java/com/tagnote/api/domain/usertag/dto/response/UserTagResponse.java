package com.tagnote.api.domain.usertag.dto.response;

import com.tagnote.application.usertag.model.UserTagView;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class UserTagResponse {

    private Long userTagId;

    private String name;

    @Schema(allowableValues = {"PUBLIC", "PRIVATE"})
    private String visibility;

    public static UserTagResponse from(UserTagView view) {
        return builder()
                .userTagId(view.userTagId())
                .name(view.name())
                .visibility(view.visibility().name())
                .build();
    }
}
