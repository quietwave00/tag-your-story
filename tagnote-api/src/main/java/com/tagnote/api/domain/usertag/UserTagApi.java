package com.tagnote.api.domain.usertag;

import com.tagnote.api.domain.usertag.dto.request.SaveUserTagItemRequest;
import com.tagnote.api.domain.usertag.dto.request.UpdateSavedCatalogMemoRequest;
import com.tagnote.api.domain.usertag.dto.request.UpdateUserTagRequest;
import com.tagnote.api.domain.usertag.dto.response.MyUserTagListResponse;
import com.tagnote.api.domain.usertag.dto.response.SaveUserTagItemResponse;
import com.tagnote.api.domain.usertag.dto.response.SavedCatalogResponse;
import com.tagnote.api.domain.usertag.dto.response.UserTagResponse;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.utils.api.ApiResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "UserTag Collection", description = "커스텀 태그 컬렉션: 카탈로그 다중 저장, 내 태그, 태그·메모 수정, 태그에서 제거")
public interface UserTagApi {

    @Operation(summary = "카탈로그를 내 태그 여러 개에 저장",
            description = "인증 필요. Spotify ID로 Track/Album/Artist를 Catalog에 확보(필요 시 import)한 뒤, 지정한 내 태그와 "
                    + "새 태그에 한 번에 저장한다. 저장 카탈로그는 사용자당 카탈로그 1건이고 메모도 1개다. "
                    + "이미 연결된 태그는 오류 없이 ALREADY_SAVED로 응답한다. "
                    + "ARTIST는 시스템 태그 수집 없이 이름·이미지만 저장하는 최소 import다. Catalog에 없으면 Spotify Artist를 "
                    + "조회해 만들고, 이미 있지만 이미지가 없으면 Spotify를 조회해 이미지를 채운다(이 이미지 조회 실패는 "
                    + "저장을 막지 않는다).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "저장 성공. 다음 오류는 기존 정책상 HTTP 200, success=false와 "
                    + "response.exceptionCode/status로 표현: USER_TAG_NOT_FOUND(404, 없는 userTagId), "
                    + "USER_TAG_ACCESS_DENIED(403, 타인 태그 지정), TRACK_NOT_FOUND/ALBUM_NOT_FOUND/ARTIST_NOT_FOUND(404), "
                    + "SPOTIFY_EXCEPTION(503, selection 실패. DB 쓰기 없음), USER_NOT_FOUND(404), USER_INACTIVE(403), "
                    + "ACCOUNT_WITHDRAWN(401)", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "subjectType/spotifyId 누락, 태그 미지정, 빈 태그 이름, "
                    + "memo 500자 초과 등 요청 validation 실패", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<SaveUserTagItemResponse> saveItems(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    description = "subjectType·spotifyId 필수, memo 선택, userTagIds와 newUserTags 중 하나 이상 필수")
            SaveUserTagItemRequest request,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "내 태그 목록",
            description = "인증 필요. 비공개 포함 내 태그 전체와 태그별 항목 수를 최근 생성 순으로 반환한다. "
                    + "subjectType과 spotifyId를 함께 주면 태그별 저장 여부(saved)와 현재 메모(savedCatalog)를 함께 "
                    + "반환한다(저장 다이얼로그 초기값용). 이때 Catalog import는 하지 않으며, Catalog에 없거나 저장 전이면 "
                    + "saved는 모두 false, savedCatalog는 null이다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공. subjectType과 spotifyId 중 하나만 주면 HTTP 200, "
                    + "success=false, exceptionCode=INVALID_SAVED_CATALOG_SUBJECT, status=400", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "subjectType 값 오류", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<MyUserTagListResponse> getMyUserTags(
            @Parameter(name = "subjectType", in = ParameterIn.QUERY, required = false,
                    description = "TRACK, ALBUM 또는 ARTIST. spotifyId와 함께 전달") SavedCatalogSubjectType subjectType,
            @Parameter(name = "spotifyId", in = ParameterIn.QUERY, required = false,
                    description = "Spotify Track ID, Album ID 또는 Artist ID. subjectType과 함께 전달") String spotifyId,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "내 태그 수정", description = "인증 및 태그 소유자 필요. name과 visibility 중 전달한 값만 바꾼다. "
            + "이름은 변형하지 않고 exact-name으로 비교한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공. 다음 오류는 기존 정책상 HTTP 200, success=false와 "
                    + "response.exceptionCode/status로 표현: USER_TAG_NOT_FOUND(404), USER_TAG_ACCESS_DENIED(403), "
                    + "USER_TAG_NAME_DUPLICATED(409, 내 다른 태그와 같은 이름), USER_NOT_FOUND(404), USER_INACTIVE(403), "
                    + "ACCOUNT_WITHDRAWN(401)", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "변경 값 없음, 공백 이름, 255자 초과, visibility 값 오류",
                    content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<UserTagResponse> updateUserTag(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    description = "name, visibility 중 하나 이상") UpdateUserTagRequest request,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "저장 카탈로그 메모 수정", description = "인증 및 저장한 사용자 필요. 메모는 카탈로그 단위이므로 "
            + "이 카탈로그가 담긴 모든 태그에서 같은 메모가 보인다. memo가 null 또는 빈 문자열이면 메모를 지운다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공. 다음 오류는 기존 정책상 HTTP 200, success=false와 "
                    + "response.exceptionCode/status로 표현: SAVED_CATALOG_NOT_FOUND(404), "
                    + "SAVED_CATALOG_ACCESS_DENIED(403), USER_NOT_FOUND(404), USER_INACTIVE(403), ACCOUNT_WITHDRAWN(401)",
                    useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "memo 500자 초과", content = @Content),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<SavedCatalogResponse> updateMemo(
            @Parameter(name = "savedCatalogId", in = ParameterIn.PATH, required = true) Long savedCatalogId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true) UpdateSavedCatalogMemoRequest request,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "태그에서 저장 카탈로그 제거", description = "인증 및 태그 소유자 필요. 해당 태그에서만 제거한다. "
            + "마지막 태그였다면 저장 카탈로그와 메모도 함께 삭제한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "빈 ApiResult 성공. 다음 오류는 기존 정책상 HTTP 200, "
                    + "success=false와 response.exceptionCode/status로 표현: USER_TAG_NOT_FOUND(404), "
                    + "USER_TAG_ACCESS_DENIED(403), USER_TAG_ITEM_NOT_FOUND(404, 이 태그에 없는 항목), USER_NOT_FOUND(404), "
                    + "USER_INACTIVE(403), ACCOUNT_WITHDRAWN(401)", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<Void> removeItem(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(name = "savedCatalogId", in = ParameterIn.PATH, required = true) Long savedCatalogId,
            @Parameter(hidden = true) Long userId
    );

    @Operation(summary = "태그 삭제", description = "인증 및 태그 소유자 필요(COLLECTION-003, ADR-040). 하드 삭제이며 되돌릴 수 없다. "
            + "태그, 태그의 항목, 댓글, 좋아요, 이 태그의 COMMENT·LIKE 알림을 함께 지운다. 다른 태그에 남지 않은 저장 카탈로그는 "
            + "메모와 함께 삭제한다. PRIVATE 태그와 다른 사용자가 좋아요·댓글을 단 태그도 삭제할 수 있다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "빈 ApiResult 성공. 다음 오류는 기존 정책상 HTTP 200, success=false와 "
                    + "response.exceptionCode/status로 표현: USER_TAG_NOT_FOUND(404), USER_TAG_ACCESS_DENIED(403, 다른 사용자의 태그), "
                    + "USER_NOT_FOUND(404), USER_INACTIVE(403), ACCOUNT_WITHDRAWN(401)", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "403", description = "미인증 사용자", content = @Content)
    })
    ApiResult<Void> deleteUserTag(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(hidden = true) Long userId
    );
}
