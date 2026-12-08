package com.tagnote.api.domain.comment;

import com.tagnote.api.domain.comment.dto.request.CreateUserTagCommentRequest;
import com.tagnote.api.domain.comment.dto.request.UpdateUserTagCommentRequest;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentCountResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentListResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagReplyListResponse;
import com.tagnote.core.utils.api.ApiResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "UserTag Comment", description = "태그(컬렉션) 댓글 API(COLLECTION-003). PUBLIC 태그에만 댓글을 쓰고 조회한다. "
        + "PRIVATE 태그와 없는 태그는 소유자를 포함해 모두 USER_TAG_NOT_FOUND다. 오류는 기존 CustomException 정책대로 "
        + "HTTP 200, success=false, response.exceptionCode/status로 표현하고, 요청 validation 실패와 음수 page만 HTTP 400이다.")
public interface UserTagCommentApi {

    String OPTIONAL_AUTH = "인증 선택(토큰 없음 = 비로그인, mine=false). 만료·위변조 토큰은 비로그인으로 처리되지 않고 "
            + "기존 인증 필터 오류가 난다.";
    String USER_STATE_ERRORS = "USER_NOT_FOUND(404), USER_INACTIVE(403), ACCOUNT_WITHDRAWN(401)";

    @Operation(summary = "태그 최상위 댓글 목록",
            description = OPTIONAL_AUTH + " 게시 상태 최상위 댓글을 작성 시각 desc(동률 id desc)로 0-based page당 20개 반환하고, "
                    + "댓글별 게시 상태 대댓글 수(replyCount)를 함께 준다. 지운 댓글과 그 대댓글은 보이지 않는다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공. USER_TAG_NOT_FOUND(404, 없는 태그·PRIVATE 태그)는 "
                    + "success=false", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content)
    })
    ApiResult<UserTagCommentListResponse> getComments(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = "0-based, 크기 20, 기본 0. 음수면 400") int page,
            @Parameter(hidden = true) Long viewerId
    );

    @Operation(summary = "태그 대댓글 목록",
            description = OPTIONAL_AUTH + " 같은 태그의 게시 상태 최상위 댓글에 달린 게시 상태 대댓글을 작성 시각 asc(동률 id asc)로 "
                    + "0-based page당 5개 반환한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공. USER_TAG_NOT_FOUND(404), COMMENT_NOT_FOUND(404, 없는 댓글·"
                    + "다른 태그의 댓글·지운 댓글·대댓글)는 success=false", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content)
    })
    ApiResult<UserTagReplyListResponse> getReplies(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(name = "commentId", in = ParameterIn.PATH, required = true, description = "최상위 댓글 ID") Long commentId,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = "0-based, 크기 5, 기본 0. 음수면 400") int page,
            @Parameter(hidden = true) Long viewerId
    );

    @Operation(summary = "태그 댓글 수",
            description = "인증 불필요. 화면에 보이는 댓글 수(게시 상태 최상위 댓글 + 부모가 게시 상태인 게시 상태 대댓글).")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "response.count. USER_TAG_NOT_FOUND(404)는 success=false",
            useReturnTypeSchema = true))
    ApiResult<UserTagCommentCountResponse> countComments(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId
    );

    @Operation(summary = "태그 댓글 작성",
            description = "ROLE_USER 필요. parentId가 없으면 최상위 댓글, 있으면 같은 태그의 게시 상태 최상위 댓글에 대댓글(1단계)을 단다. "
                    + "최상위 댓글 작성자가 태그 소유자가 아니면 소유자에게 COMMENT 알림(contentId=태그 ID)을 보낸다. "
                    + "대댓글과 자기 태그 댓글은 알림이 없다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "작성 성공, response는 작성한 댓글(mine=true). 다음 오류는 success=false: "
                    + "USER_TAG_NOT_FOUND(404), COMMENT_NOT_FOUND(404, 부모가 없거나 다른 태그이거나 지워짐), "
                    + "INVALID_COMMENT_PARENT(400, 부모가 대댓글), " + USER_STATE_ERRORS, useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "content 누락·공백·255자 초과", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<UserTagCommentResponse> create(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    description = "content: 필수·공백 불가·최대 255자, parentId: 선택") CreateUserTagCommentRequest request,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "태그 댓글 수정", description = "ROLE_USER와 댓글 작성자 필요. 게시 상태 댓글만 수정한다. "
            + "태그가 PRIVATE이어도 작성자는 자기 댓글을 수정할 수 있다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공. 다음 오류는 success=false: COMMENT_NOT_FOUND(404, 없거나 "
                    + "지운 댓글), COMMENT_ACCESS_DENIED(403, 작성자 아님), "
                    + USER_STATE_ERRORS, useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "content 누락·공백·255자 초과", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<UserTagCommentResponse> update(
            @Parameter(name = "commentId", in = ParameterIn.PATH, required = true) Long commentId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    description = "content: 필수·공백 불가·최대 255자") UpdateUserTagCommentRequest request,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "태그 댓글 삭제", description = "ROLE_USER와 댓글 작성자 필요. REMOVAL로 소프트 삭제한다. "
            + "태그가 PRIVATE이어도 작성자는 자기 댓글을 삭제할 수 있다. "
            + "최상위 댓글을 지우면 그 대댓글도 목록과 댓글 수에서 숨겨진다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "빈 ApiResult 성공. 다음 오류는 success=false: COMMENT_NOT_FOUND(404, "
                    + "없거나 이미 지운 댓글), COMMENT_ACCESS_DENIED(403), " + USER_STATE_ERRORS,
                    useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증", content = @Content)
    })
    ApiResult<Void> delete(
            @Parameter(name = "commentId", in = ParameterIn.PATH, required = true) Long commentId,
            @Parameter(hidden = true) Long userId
    );
}
