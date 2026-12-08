package com.tagnote.api.domain.usertag;

import com.tagnote.api.annotations.CurrentUserId;
import com.tagnote.api.domain.usertag.dto.request.SaveUserTagItemRequest;
import com.tagnote.api.domain.usertag.dto.request.UpdateSavedCatalogMemoRequest;
import com.tagnote.api.domain.usertag.dto.request.UpdateUserTagRequest;
import com.tagnote.api.domain.usertag.dto.response.MyUserTagListResponse;
import com.tagnote.api.domain.usertag.dto.response.SaveUserTagItemResponse;
import com.tagnote.api.domain.usertag.dto.response.SavedCatalogResponse;
import com.tagnote.api.domain.usertag.dto.response.UserTagResponse;
import com.tagnote.application.usertag.UserTagDeletionService;
import com.tagnote.application.usertag.UserTagItemCommandService;
import com.tagnote.application.usertag.UserTagQueryService;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.utils.api.ApiResult;
import com.tagnote.core.utils.api.ApiUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class UserTagController implements UserTagApi {

    private final UserTagItemCommandService commandService;
    private final UserTagQueryService queryService;
    private final UserTagDeletionService deletionService;

    /*
     * 카탈로그를 내 태그 여러 개에 저장한다.
     */
    @PreAuthorize("hasRole('USER')")
    @PostMapping("/user-tags/items")
    @Override
    public ApiResult<SaveUserTagItemResponse> saveItems(@RequestBody @Valid SaveUserTagItemRequest request,
                                                        @CurrentUserId Long userId) {
        return ApiUtils.success(SaveUserTagItemResponse.from(commandService.save(request.toCommand(userId))));
    }

    /*
     * 내 태그 목록을 조회한다.
     */
    @PreAuthorize("hasRole('USER')")
    @GetMapping("/users/me/user-tags")
    @Override
    public ApiResult<MyUserTagListResponse> getMyUserTags(
            @RequestParam(value = "subjectType", required = false) SavedCatalogSubjectType subjectType,
            @RequestParam(value = "spotifyId", required = false) String spotifyId,
            @CurrentUserId Long userId
    ) {
        return ApiUtils.success(MyUserTagListResponse.from(queryService.getMyUserTags(userId, subjectType, spotifyId)));
    }

    /*
     * 내 태그의 이름이나 공개 범위를 수정한다.
     */
    @PreAuthorize("hasRole('USER')")
    @PatchMapping("/user-tags/{userTagId}")
    @Override
    public ApiResult<UserTagResponse> updateUserTag(@PathVariable("userTagId") Long userTagId,
                                                    @RequestBody @Valid UpdateUserTagRequest request,
                                                    @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagResponse.from(commandService.updateUserTag(request.toCommand(userId, userTagId))));
    }

    /*
     * 저장 카탈로그의 메모를 수정한다.
     */
    @PreAuthorize("hasRole('USER')")
    @PatchMapping("/saved-catalogs/{savedCatalogId}")
    @Override
    public ApiResult<SavedCatalogResponse> updateMemo(@PathVariable("savedCatalogId") Long savedCatalogId,
                                                      @RequestBody @Valid UpdateSavedCatalogMemoRequest request,
                                                      @CurrentUserId Long userId) {
        return ApiUtils.success(SavedCatalogResponse.from(
                commandService.updateMemo(userId, savedCatalogId, request.getMemo())
        ));
    }

    /*
     * 태그에서 저장 카탈로그를 제거한다.
     */
    @PreAuthorize("hasRole('USER')")
    @DeleteMapping("/user-tags/{userTagId}/items/{savedCatalogId}")
    @Override
    public ApiResult<Void> removeItem(@PathVariable("userTagId") Long userTagId,
                                      @PathVariable("savedCatalogId") Long savedCatalogId,
                                      @CurrentUserId Long userId) {
        commandService.removeItem(userId, userTagId, savedCatalogId);
        return ApiUtils.success();
    }

    /*
     * 내 태그를 삭제한다(댓글·좋아요·알림·항목 포함 하드 삭제).
     */
    @PreAuthorize("hasRole('USER')")
    @DeleteMapping("/user-tags/{userTagId}")
    @Override
    public ApiResult<Void> deleteUserTag(@PathVariable("userTagId") Long userTagId, @CurrentUserId Long userId) {
        deletionService.delete(userId, userTagId);
        return ApiUtils.success();
    }
}
