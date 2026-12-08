package com.tagnote.application.comment;

import com.tagnote.application.comment.model.UserTagCommentView;
import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.application.usertag.PublicUserTagGuard;
import com.tagnote.core.domain.comment.UserTagCommentEntity;
import com.tagnote.core.domain.event.publisher.CommonEventPublisher;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.infrastructure.persistence.comment.UserTagCommentJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * 태그 댓글 쓰기(COLLECTION-003, ADR-040). 태그 행은 잠그지 않는다. 새 댓글은 PUBLIC 태그인지 가볍게 확인하고 쓰며,
 * 작성자의 자기 댓글 수정·삭제는 태그가 PRIVATE이어도 허용한다.
 * 외부 호출은 없다.
 */
@Service
@RequiredArgsConstructor
public class UserTagCommentCommandService {

    private final ActiveUserWriteGuard activeUserWriteGuard;
    private final PublicUserTagGuard publicUserTagGuard;
    private final UserTagCommentJpaRepository comments;
    private final CommonEventPublisher events;

    /*
     * parentId가 없으면 최상위 댓글, 있으면 같은 태그의 게시 상태 최상위 댓글에 대댓글을 단다.
     * 기존 Board 댓글 규칙대로 최상위 댓글만, 작성자가 태그 소유자가 아닐 때 COMMENT 알림을 보낸다.
     */
    @Transactional
    public UserTagCommentView create(Long userId, Long userTagId, String content, Long parentId) {
        UserEntity author = activeUserWriteGuard.lock(userId);
        UserTagEntity userTag = publicUserTagGuard.get(userTagId);

        UserTagCommentEntity comment;
        if (parentId == null) {
            comment = UserTagCommentEntity.create(userTag, author, content);
        } else {
            UserTagCommentEntity parent = comments.findById(parentId)
                    .filter(found -> found.belongsTo(userTagId) && found.isPosted())
                    .orElseThrow(() -> new CustomException(ExceptionCode.COMMENT_NOT_FOUND));
            if (!parent.isTopLevel()) {
                throw new CustomException(ExceptionCode.INVALID_COMMENT_PARENT);
            }
            comment = UserTagCommentEntity.reply(parent, author, content);
        }
        comments.save(comment);

        if (parentId == null && !userTag.isOwnedBy(userId)) {
            events.onUserTagEvent(author.toUser(), userTag.getOwner().getUserId(), userTagId,
                    NotificationType.COMMENT);
        }
        return UserTagCommentView.of(comment, userId);
    }

    @Transactional
    public UserTagCommentView edit(Long userId, Long commentId, String content) {
        activeUserWriteGuard.lock(userId);
        UserTagCommentEntity comment = getWritableComment(userId, commentId);
        comment.edit(content);
        comments.saveAndFlush(comment);
        return UserTagCommentView.of(comment, userId);
    }

    /*
     * 소프트 삭제. 최상위 댓글을 지우면 그 대댓글도 목록과 댓글 수에서 함께 숨겨진다.
     */
    @Transactional
    public void remove(Long userId, Long commentId) {
        activeUserWriteGuard.lock(userId);
        getWritableComment(userId, commentId).remove();
    }

    /*
     * 태그 visibility와 무관하게 작성자는 자기 댓글을 고친다. 태그가 아니라 댓글 행만 잠가 같은 댓글의
     * 동시 수정·삭제와 태그 삭제를 직렬화한다. 태그 삭제가 먼저 커밋되면 행이 없으므로 COMMENT_NOT_FOUND다.
     */
    private UserTagCommentEntity getWritableComment(Long userId, Long commentId) {
        UserTagCommentEntity comment = comments.findByIdForUpdate(commentId)
                .orElseThrow(() -> new CustomException(ExceptionCode.COMMENT_NOT_FOUND));
        if (!comment.isPosted()) {
            throw new CustomException(ExceptionCode.COMMENT_NOT_FOUND);
        }
        if (!comment.isWrittenBy(userId)) {
            throw new CustomException(ExceptionCode.COMMENT_ACCESS_DENIED);
        }
        return comment;
    }
}
