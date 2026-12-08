package com.tagnote.api.domain.like;

import com.tagnote.api.domain.like.dto.response.LikedCollectionListResponse;
import com.tagnote.api.domain.like.dto.response.UserTagLikeResponse;
import com.tagnote.core.utils.api.ApiResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "UserTag Like", description = "태그(컬렉션) 좋아요와 마이페이지 좋아요한 컬렉션(COLLECTION-003). PUBLIC 태그만 "
        + "좋아요할 수 있다. PRIVATE 태그와 없는 태그는 소유자를 포함해 모두 USER_TAG_NOT_FOUND다. 오류는 기존 CustomException "
        + "정책대로 HTTP 200, success=false, response.exceptionCode/status로 표현한다.")
public interface UserTagLikeApi {

    String ERRORS = "다음 오류는 success=false: USER_TAG_NOT_FOUND(404, 없는 태그·PRIVATE 태그), USER_NOT_FOUND(404), "
            + "USER_INACTIVE(403), ACCOUNT_WITHDRAWN(401)";

    @Operation(summary = "태그 좋아요",
            description = "ROLE_USER 필요. 멱등: 이미 좋아요했으면 아무것도 바꾸지 않고 성공한다(좋아요 수 증가 없음, 409 없음). "
                    + "내 태그도 좋아요할 수 있다. 새 좋아요이고 태그 소유자가 아니면 소유자에게 LIKE 알림(contentId=태그 ID)을 보낸다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "response {liked=true, likeCount}. " + ERRORS,
                    useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<UserTagLikeResponse> like(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "태그 좋아요 취소",
            description = "ROLE_USER 필요. 멱등: 좋아요가 없어도 성공하고 좋아요 수를 바꾸지 않는다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "response {liked=false, likeCount}. " + ERRORS,
                    useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<UserTagLikeResponse> unlike(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "내 태그 좋아요 여부", description = "ROLE_USER 필요.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "response {liked, likeCount}. USER_TAG_NOT_FOUND(404)는 "
                    + "success=false", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<UserTagLikeResponse> getMyLike(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "내가 좋아요한 컬렉션",
            description = "ROLE_USER 필요. 좋아요한 PUBLIC 컬렉션 카드를 좋아요한 시각 desc(동률 좋아요 id desc)로 반환한다. "
                    + "PRIVATE으로 바뀐 태그는 숨기고, PUBLIC으로 돌아오면 다시 보인다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "response.collections/totalCount", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page가 음수거나 정수가 아님", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<LikedCollectionListResponse> likedCollections(
            @Parameter(name = "page", in = ParameterIn.QUERY, description = "0-based, 기본값 0, 크기 8",
                    schema = @Schema(defaultValue = "0", minimum = "0")) int page,
            @Parameter(hidden = true) Long userId
    );
}
