package com.tagnote.api.domain.comment;

import com.tagnote.api.annotations.CurrentUserId;
import com.tagnote.api.domain.comment.dto.request.CreateUserTagCommentRequest;
import com.tagnote.api.domain.comment.dto.request.UpdateUserTagCommentRequest;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentCountResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentListResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagCommentResponse;
import com.tagnote.api.domain.comment.dto.response.UserTagReplyListResponse;
import com.tagnote.application.comment.UserTagCommentCommandService;
import com.tagnote.application.comment.UserTagCommentQueryService;
import com.tagnote.core.utils.api.ApiResult;
import com.tagnote.core.utils.api.ApiUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/*
 * 태그(컬렉션) 댓글. URL은 태그 하위(/user-tags/{id}/comments)와 댓글 리소스(/user-tag-comments/{commentId})를 함께 다룬다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class UserTagCommentController implements UserTagCommentApi {

    private final UserTagCommentCommandService commandService;
    private final UserTagCommentQueryService queryService;

    /*
     * 태그의 최상위 댓글 목록을 조회한다. 비로그인이면 viewerId는 null이다.
     */
    @GetMapping("/user-tags/{userTagId}/comments")
    @Override
    public ApiResult<UserTagCommentListResponse> getComments(@PathVariable("userTagId") Long userTagId,
                                                             @RequestParam(value = "page", defaultValue = "0") int page,
                                                             @CurrentUserId Long viewerId) {
        requireValidPage(page);
        return ApiUtils.success(UserTagCommentListResponse.from(queryService.getComments(userTagId, viewerId, page)));
    }

    /*
     * 최상위 댓글의 대댓글 목록을 조회한다.
     */
    @GetMapping("/user-tags/{userTagId}/comments/{commentId}/replies")
    @Override
    public ApiResult<UserTagReplyListResponse> getReplies(@PathVariable("userTagId") Long userTagId,
                                                          @PathVariable("commentId") Long commentId,
                                                          @RequestParam(value = "page", defaultValue = "0") int page,
                                                          @CurrentUserId Long viewerId) {
        requireValidPage(page);
        return ApiUtils.success(UserTagReplyListResponse.from(
                queryService.getReplies(userTagId, commentId, viewerId, page)
        ));
    }

    /*
     * 태그의 댓글 수를 조회한다.
     */
    @GetMapping("/user-tags/{userTagId}/comments/count")
    @Override
    public ApiResult<UserTagCommentCountResponse> countComments(@PathVariable("userTagId") Long userTagId) {
        return ApiUtils.success(new UserTagCommentCountResponse(queryService.countComments(userTagId)));
    }

    /*
     * 태그에 댓글이나 대댓글을 작성한다.
     */
    @PreAuthorize("hasRole('USER')")
    @PostMapping("/user-tags/{userTagId}/comments")
    @Override
    public ApiResult<UserTagCommentResponse> create(@PathVariable("userTagId") Long userTagId,
                                                    @RequestBody @Valid CreateUserTagCommentRequest request,
                                                    @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagCommentResponse.from(
                commandService.create(userId, userTagId, request.getContent(), request.getParentId())
        ));
    }

    /*
     * 내 댓글을 수정한다.
     */
    @PreAuthorize("hasRole('USER')")
    @PatchMapping("/user-tag-comments/{commentId}")
    @Override
    public ApiResult<UserTagCommentResponse> update(@PathVariable("commentId") Long commentId,
                                                    @RequestBody @Valid UpdateUserTagCommentRequest request,
                                                    @CurrentUserId Long userId) {
        return ApiUtils.success(UserTagCommentResponse.from(commandService.edit(userId, commentId, request.getContent())));
    }

    /*
     * 내 댓글을 삭제한다.
     */
    @PreAuthorize("hasRole('USER')")
    @DeleteMapping("/user-tag-comments/{commentId}")
    @Override
    public ApiResult<Void> delete(@PathVariable("commentId") Long commentId, @CurrentUserId Long userId) {
        commandService.remove(userId, commentId);
        return ApiUtils.success();
    }

    private void requireValidPage(int page) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be 0 or greater");
        }
    }
}
