package com.tagnote.api.domain.usertag;

import com.tagnote.api.domain.usertag.dto.response.CollectionCountResponse;
import com.tagnote.api.domain.usertag.dto.response.CollectionDetailResponse;
import com.tagnote.api.domain.usertag.dto.response.CollectionListResponse;
import com.tagnote.application.usertag.model.CollectionOrderType;
import com.tagnote.core.utils.api.ApiResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "UserTag Collection 조회", description = "공개 컬렉션 조회: 카탈로그가 저장된 공개 태그 목록·건수, 컬렉션 상세")
public interface CollectionApi {

    String PAGE_DESCRIPTION = "0-based page, size 8. 음수면 400";
    String ORDER_TYPE_DESCRIPTION = "SAVED_AT(기본): 그 태그에 저장된 시각 desc. LIKE: 태그 좋아요 수 desc, 동률은 SAVED_AT 순서. "
            + "그 외 값은 400";

    @Operation(summary = "Track이 저장된 공개 컬렉션 목록",
            description = "인증 불필요. 이 Track을 담은 PUBLIC 태그 카드를 order-type 순서로 반환한다(SAVED_AT은 저장 시각 desc, "
                    + "LIKE는 좋아요 수 desc, 동률은 저장 시각 desc·저장 id desc). 카드에 likeCount를 포함한다. "
                    + "Catalog에 없는 Track은 import하지 않고 "
                    + "빈 목록과 totalCount=0을 준다. 카드의 previewItems는 태그의 최신 저장순 0~4개이며, 4개 미만이면 빈 칸을 "
                    + "회색으로, 1개면 분할 없이 크게 표시한다(클라이언트 렌더링 규칙).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content)
    })
    ApiResult<CollectionListResponse> getTrackCollections(
            @Parameter(name = "spotifyTrackId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Track ID") String spotifyTrackId,
            @Parameter(name = "order-type", in = ParameterIn.QUERY, required = false, example = "SAVED_AT",
                    description = ORDER_TYPE_DESCRIPTION) CollectionOrderType orderType,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = PAGE_DESCRIPTION + ". 기본 0") int page
    );

    @Operation(summary = "Album이 저장된 공개 컬렉션 목록",
            description = "인증 불필요. Track 목록과 같은 규칙으로 이 Album을 담은 PUBLIC 태그 카드를 반환한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content)
    })
    ApiResult<CollectionListResponse> getAlbumCollections(
            @Parameter(name = "spotifyAlbumId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Album ID") String spotifyAlbumId,
            @Parameter(name = "order-type", in = ParameterIn.QUERY, required = false, example = "SAVED_AT",
                    description = ORDER_TYPE_DESCRIPTION) CollectionOrderType orderType,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = PAGE_DESCRIPTION + ". 기본 0") int page
    );

    @Operation(summary = "Artist가 저장된 공개 컬렉션 목록",
            description = "인증 불필요. Track 목록과 같은 규칙으로 이 Artist를 담은 PUBLIC 태그 카드를 반환한다. "
                    + "Catalog에 없는 Artist는 import하지 않고 빈 목록과 totalCount=0을 준다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content)
    })
    ApiResult<CollectionListResponse> getArtistCollections(
            @Parameter(name = "spotifyArtistId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Artist ID") String spotifyArtistId,
            @Parameter(name = "order-type", in = ParameterIn.QUERY, required = false, example = "SAVED_AT",
                    description = ORDER_TYPE_DESCRIPTION) CollectionOrderType orderType,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = PAGE_DESCRIPTION + ". 기본 0") int page
    );

    @Operation(summary = "Track이 저장된 공개 컬렉션 수",
            description = "인증 불필요. Catalog에 없으면 0.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true))
    ApiResult<CollectionCountResponse> countTrackCollections(
            @Parameter(name = "spotifyTrackId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Track ID") String spotifyTrackId
    );

    @Operation(summary = "Album이 저장된 공개 컬렉션 수",
            description = "인증 불필요. Catalog에 없으면 0.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true))
    ApiResult<CollectionCountResponse> countAlbumCollections(
            @Parameter(name = "spotifyAlbumId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Album ID") String spotifyAlbumId
    );

    @Operation(summary = "Artist가 저장된 공개 컬렉션 수",
            description = "인증 불필요. Catalog에 없으면 0.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true))
    ApiResult<CollectionCountResponse> countArtistCollections(
            @Parameter(name = "spotifyArtistId", in = ParameterIn.PATH, required = true,
                    description = "Spotify Artist ID") String spotifyArtistId
    );

    @Operation(summary = "컬렉션 상세",
            description = "인증 선택. 태그 정보(tag)와 항목 페이지(items, 저장 시각 desc, 동률은 저장 id desc)를 반환한다. "
                    + "PUBLIC 태그는 누구나, PRIVATE 태그는 소유자만 조회한다. tag에 likeCount(PRIVATE은 0)를 포함한다. "
                    + "조회자의 좋아요 여부는 GET /api/user-tags/{userTagId}/likes/me로 따로 조회한다. "
                    + "토큰 없이 호출하면 비로그인으로 처리하지만, "
                    + "만료되었거나 잘못된 토큰을 보내면 비로그인으로 처리되지 않고 기존 인증 필터 오류가 반환된다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공. 없는 태그 또는 다른 사용자의 PRIVATE 태그는 "
                    + "존재를 숨기기 위해 같은 응답으로, 기존 정책상 HTTP 200, success=false, "
                    + "exceptionCode=USER_TAG_NOT_FOUND, status=404", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "page 음수 또는 타입 오류", content = @Content),
            @ApiResponse(responseCode = "401", description = "토큰을 보냈지만 만료·위변조된 경우 기존 인증 필터가 ExceptionResponse로 응답"
                    + "(TOKEN_HAS_EXPIRED, TOKEN_HAS_TEMPERED 등)",
                    content = @Content)
    })
    ApiResult<CollectionDetailResponse> getCollection(
            @Parameter(name = "userTagId", in = ParameterIn.PATH, required = true) Long userTagId,
            @Parameter(name = "page", in = ParameterIn.QUERY, required = false, example = "0",
                    description = PAGE_DESCRIPTION + ". 기본 0") int page,
            @Parameter(hidden = true) Long viewerId
    );
}
