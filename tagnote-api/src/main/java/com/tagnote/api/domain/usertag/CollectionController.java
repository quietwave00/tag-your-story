package com.tagnote.api.domain.usertag;

import com.tagnote.api.annotations.CurrentUserId;
import com.tagnote.api.domain.usertag.dto.response.CollectionCountResponse;
import com.tagnote.api.domain.usertag.dto.response.CollectionDetailResponse;
import com.tagnote.api.domain.usertag.dto.response.CollectionListResponse;
import com.tagnote.application.usertag.CollectionQueryService;
import com.tagnote.application.usertag.model.CollectionOrderType;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.utils.api.ApiResult;
import com.tagnote.core.utils.api.ApiUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/*
 * 공개 컬렉션 조회. 인증된 쓰기(UserTagController)와 분리해 인증 없이 호출할 수 있다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class CollectionController implements CollectionApi {

    private final CollectionQueryService queryService;

    /*
     * Track이 저장된 공개 컬렉션 목록을 조회한다.
     */
    @GetMapping("/catalog/tracks/{spotifyTrackId}/collections")
    @Override
    public ApiResult<CollectionListResponse> getTrackCollections(
            @PathVariable("spotifyTrackId") String spotifyTrackId,
            @RequestParam(value = "order-type", defaultValue = "SAVED_AT") CollectionOrderType orderType,
            @RequestParam(value = "page", defaultValue = "0") int page
    ) {
        requireValidPage(page);
        return ApiUtils.success(CollectionListResponse.from(
                queryService.getCollections(SavedCatalogSubjectType.TRACK, spotifyTrackId, orderType, page)
        ));
    }

    /*
     * Album이 저장된 공개 컬렉션 목록을 조회한다.
     */
    @GetMapping("/catalog/albums/{spotifyAlbumId}/collections")
    @Override
    public ApiResult<CollectionListResponse> getAlbumCollections(
            @PathVariable("spotifyAlbumId") String spotifyAlbumId,
            @RequestParam(value = "order-type", defaultValue = "SAVED_AT") CollectionOrderType orderType,
            @RequestParam(value = "page", defaultValue = "0") int page
    ) {
        requireValidPage(page);
        return ApiUtils.success(CollectionListResponse.from(
                queryService.getCollections(SavedCatalogSubjectType.ALBUM, spotifyAlbumId, orderType, page)
        ));
    }

    /*
     * Artist가 저장된 공개 컬렉션 목록을 조회한다.
     */
    @GetMapping("/catalog/artists/{spotifyArtistId}/collections")
    @Override
    public ApiResult<CollectionListResponse> getArtistCollections(
            @PathVariable("spotifyArtistId") String spotifyArtistId,
            @RequestParam(value = "order-type", defaultValue = "SAVED_AT") CollectionOrderType orderType,
            @RequestParam(value = "page", defaultValue = "0") int page
    ) {
        requireValidPage(page);
        return ApiUtils.success(CollectionListResponse.from(
                queryService.getCollections(SavedCatalogSubjectType.ARTIST, spotifyArtistId, orderType, page)
        ));
    }

    /*
     * Track이 저장된 공개 컬렉션 수를 조회한다.
     */
    @GetMapping("/catalog/tracks/{spotifyTrackId}/collections/count")
    @Override
    public ApiResult<CollectionCountResponse> countTrackCollections(
            @PathVariable("spotifyTrackId") String spotifyTrackId
    ) {
        return ApiUtils.success(CollectionCountResponse.from(
                queryService.countCollections(SavedCatalogSubjectType.TRACK, spotifyTrackId)
        ));
    }

    /*
     * Album이 저장된 공개 컬렉션 수를 조회한다.
     */
    @GetMapping("/catalog/albums/{spotifyAlbumId}/collections/count")
    @Override
    public ApiResult<CollectionCountResponse> countAlbumCollections(
            @PathVariable("spotifyAlbumId") String spotifyAlbumId
    ) {
        return ApiUtils.success(CollectionCountResponse.from(
                queryService.countCollections(SavedCatalogSubjectType.ALBUM, spotifyAlbumId)
        ));
    }

    /*
     * Artist가 저장된 공개 컬렉션 수를 조회한다.
     */
    @GetMapping("/catalog/artists/{spotifyArtistId}/collections/count")
    @Override
    public ApiResult<CollectionCountResponse> countArtistCollections(
            @PathVariable("spotifyArtistId") String spotifyArtistId
    ) {
        return ApiUtils.success(CollectionCountResponse.from(
                queryService.countCollections(SavedCatalogSubjectType.ARTIST, spotifyArtistId)
        ));
    }

    /*
     * 컬렉션 상세를 조회한다. 비로그인이면 viewerId는 null이다. 조회자의 좋아요 여부는 좋아요 조회 서비스가 계산한다.
     */
    @GetMapping("/user-tags/{userTagId}")
    @Override
    public ApiResult<CollectionDetailResponse> getCollection(
            @PathVariable("userTagId") Long userTagId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @CurrentUserId Long viewerId
    ) {
        requireValidPage(page);
        return ApiUtils.success(CollectionDetailResponse.from(queryService.getCollection(userTagId, viewerId, page)));
    }

    private void requireValidPage(int page) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be 0 or greater");
        }
    }
}
