package com.tagnote.api.domain.like;

import com.tagnote.api.annotations.CurrentUserId;
import com.tagnote.api.domain.like.dto.response.LikedCollectionListResponse;
import com.tagnote.api.domain.like.dto.response.UserTagLikeResponse;
import com.tagnote.application.like.UserTagLikeCommandService;
import com.tagnote.application.like.UserTagLikeQueryService;
import com.tagnote.core.utils.api.ApiResult;
import com.tagnote.core.utils.api.ApiUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/*
 * 태그(컬렉션) 좋아요. URL은 태그 하위(/user-tags/{id}/likes)에 둔다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class UserTagLikeController implements UserTagLikeApi {

    private final UserTagLikeCommandService commandService;
    private final UserTagLikeQueryService queryService;

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/user-tags/{userTagId}/likes")
    @Override
    public ApiResult<UserTagLikeResponse> like(@PathVariable("userTagId") Long userTagId, @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagLikeResponse.from(commandService.like(userId, userTagId)));
    }

    @PreAuthorize("hasRole('USER')")
    @DeleteMapping("/user-tags/{userTagId}/likes")
    @Override
    public ApiResult<UserTagLikeResponse> unlike(@PathVariable("userTagId") Long userTagId, @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagLikeResponse.from(commandService.unlike(userId, userTagId)));
    }

    @PreAuthorize("hasRole('USER')")
    @GetMapping("/user-tags/{userTagId}/likes/me")
    @Override
    public ApiResult<UserTagLikeResponse> getMyLike(@PathVariable("userTagId") Long userTagId,
                                                    @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagLikeResponse.from(queryService.getStatus(userId, userTagId)));
    }

    @PreAuthorize("hasRole('USER')")
    @GetMapping("/users/me/liked-collections")
    @Override
    public ApiResult<LikedCollectionListResponse> likedCollections(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @CurrentUserId Long userId
    ) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be 0 or greater");
        }
        return ApiUtils.success(LikedCollectionListResponse.from(queryService.getLikedCollections(userId, page)));
    }
}
