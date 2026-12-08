package com.tagnote.application.comment;

import com.tagnote.application.comment.model.UserTagCommentPage;
import com.tagnote.application.comment.model.UserTagCommentThread;
import com.tagnote.application.comment.model.UserTagCommentView;
import com.tagnote.application.comment.model.UserTagReplyPage;
import com.tagnote.application.usertag.PublicUserTagGuard;
import com.tagnote.core.domain.comment.CommentStatus;
import com.tagnote.core.domain.comment.UserTagCommentEntity;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.infrastructure.persistence.comment.CommentReplyCountRow;
import com.tagnote.infrastructure.persistence.comment.UserTagCommentJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/*
 * 태그 댓글 조회(COLLECTION-003). PUBLIC 태그만 조회하고, 게시 상태 댓글만 보인다.
 * 페이지 크기는 기존 Board 댓글을 따른다(최상위 20, 대댓글 5).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserTagCommentQueryService {

    public static final int COMMENT_PAGE_SIZE = 20;
    public static final int REPLY_PAGE_SIZE = 5;

    private final PublicUserTagGuard publicUserTagGuard;
    private final UserTagCommentJpaRepository comments;

    /*
     * 최상위 댓글을 최신순으로 반환하고, 댓글별 게시 상태 대댓글 수를 1회 쿼리로 함께 준다.
     */
    public UserTagCommentPage getComments(Long userTagId, Long viewerId, int page) {
        publicUserTagGuard.get(userTagId);
        Page<UserTagCommentEntity> result = comments.findTopLevelComments(
                userTagId, CommentStatus.POST, PageRequest.of(page, COMMENT_PAGE_SIZE)
        );
        if (result.isEmpty()) {
            return new UserTagCommentPage(List.of(), result.getTotalElements());
        }
        List<Long> parentIds = result.stream().map(UserTagCommentEntity::getUserTagCommentId).toList();
        Map<Long, Long> replyCounts = comments.countRepliesByParentIds(parentIds, CommentStatus.POST).stream()
                .collect(Collectors.toMap(CommentReplyCountRow::parentId, CommentReplyCountRow::replyCount));
        List<UserTagCommentThread> threads = result.stream()
                .map(comment -> new UserTagCommentThread(
                        UserTagCommentView.of(comment, viewerId),
                        replyCounts.getOrDefault(comment.getUserTagCommentId(), 0L)
                ))
                .toList();
        return new UserTagCommentPage(threads, result.getTotalElements());
    }

    /*
     * 같은 태그의 게시 상태 최상위 댓글에 달린 대댓글을 작성순으로 반환한다.
     */
    public UserTagReplyPage getReplies(Long userTagId, Long commentId, Long viewerId, int page) {
        publicUserTagGuard.get(userTagId);
        UserTagCommentEntity parent = comments.findById(commentId)
                .filter(found -> found.belongsTo(userTagId) && found.canReceiveReply())
                .orElseThrow(() -> new CustomException(ExceptionCode.COMMENT_NOT_FOUND));
        Page<UserTagCommentEntity> result = comments.findReplies(
                parent.getUserTagCommentId(), CommentStatus.POST, PageRequest.of(page, REPLY_PAGE_SIZE)
        );
        return new UserTagReplyPage(
                result.stream().map(reply -> UserTagCommentView.of(reply, viewerId)).toList(),
                result.getTotalElements()
        );
    }

    /*
     * 화면에 보이는 댓글 수. 지운 최상위 댓글의 대댓글은 세지 않는다.
     */
    public long countComments(Long userTagId) {
        publicUserTagGuard.get(userTagId);
        return comments.countVisibleComments(userTagId, CommentStatus.POST);
    }
}
