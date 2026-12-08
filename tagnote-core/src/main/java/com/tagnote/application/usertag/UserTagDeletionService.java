package com.tagnote.application.usertag;

import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.notification.repository.NotificationRepository;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.infrastructure.persistence.comment.UserTagCommentJpaRepository;
import com.tagnote.infrastructure.persistence.like.UserTagLikeJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.SavedCatalogJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/*
 * 태그 하드 삭제(COLLECTION-003, ADR-040). 태그 삭제를 조율하는 이 서비스만 예외적으로 댓글·좋아요·알림의
 * bulk delete Repository를 호출한다(usertag 도메인은 comment·like를 모른다).
 * 잠금 순서는 소유자 사용자 행 → 태그 행이고, 삭제 순서는 알림 → 좋아요 → 댓글(대댓글 먼저) → 항목 → 고아 저장 카탈로그 → 태그다.
 */
@Service
@RequiredArgsConstructor
public class UserTagDeletionService {

    /*
     * 고아 저장 카탈로그 삭제의 in 목록 크기. Oracle in 목록 1000개 제한보다 작게 나눈다.
     */
    static final int SAVED_CATALOG_DELETE_CHUNK = 500;

    private static final List<NotificationType> USER_TAG_NOTIFICATION_TYPES =
            List.of(NotificationType.COMMENT, NotificationType.LIKE);

    private final ActiveUserWriteGuard activeUserWriteGuard;
    private final UserTagRepository userTagRepository;
    private final UserTagItemJpaRepository userTagItemRepository;
    private final SavedCatalogJpaRepository savedCatalogRepository;
    private final UserTagCommentJpaRepository commentRepository;
    private final UserTagLikeJpaRepository likeRepository;
    private final NotificationRepository notificationRepository;

    /*
     * 소유자만 삭제할 수 있다. PRIVATE 태그와 다른 사용자가 좋아요·댓글을 단 태그도 삭제할 수 있다.
     * 다른 태그에 남지 않은 저장 카탈로그는 메모와 함께 삭제한다(COLLECTION-001 규칙).
     */
    @Transactional
    public void delete(Long userId, Long userTagId) {
        activeUserWriteGuard.lock(userId);
        UserTagEntity userTag = userTagRepository.findByUserTagIdForUpdate(userTagId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));
        if (!userTag.isOwnedBy(userId)) {
            throw new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED);
        }

        notificationRepository.deleteBySubscriberAndContent(
                userId, String.valueOf(userTagId), USER_TAG_NOTIFICATION_TYPES
        );
        likeRepository.deleteByUserTagId(userTagId);
        commentRepository.deleteRepliesByUserTagId(userTagId);
        commentRepository.deleteTopLevelByUserTagId(userTagId);

        List<Long> savedCatalogIds = userTagItemRepository.findSavedCatalogIdsByUserTagId(userTagId);
        userTagItemRepository.deleteByUserTagId(userTagId);
        for (int from = 0; from < savedCatalogIds.size(); from += SAVED_CATALOG_DELETE_CHUNK) {
            List<Long> chunk = savedCatalogIds.subList(
                    from, Math.min(from + SAVED_CATALOG_DELETE_CHUNK, savedCatalogIds.size())
            );
            savedCatalogRepository.deleteUnlinkedByIds(chunk);
        }

        userTagRepository.delete(userTag);
    }
}
