package com.tagnote.application.like;

import com.tagnote.application.like.model.UserTagLikeStatus;
import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.application.usertag.PublicUserTagGuard;
import com.tagnote.core.domain.event.publisher.CommonEventPublisher;
import com.tagnote.core.domain.like.UserTagLikeEntity;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.infrastructure.persistence.like.UserTagLikeJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * 태그 좋아요 쓰기 트랜잭션(COLLECTION-003, ADR-040). 태그 행을 미리 잠그지 않는다.
 * 정합성은 좋아요 수 원자 UPDATE와 UNIQUE(user_id, user_tag_id)로 지킨다.
 * 좋아요 수 UPDATE를 좋아요 행 쓰기보다 먼저 해서, 태그 삭제(태그 행 → 좋아요 행 순서로 잠금)와 잠금 순서를 맞춘다.
 * 같은 사용자의 좋아요·취소는 ActiveUserWriteGuard의 사용자 행 잠금으로 직렬화된다.
 */
@Service
@RequiredArgsConstructor
public class UserTagLikeTransactionalWriter {

    private final ActiveUserWriteGuard activeUserWriteGuard;
    private final PublicUserTagGuard publicUserTagGuard;
    private final UserTagRepository userTagRepository;
    private final UserTagLikeJpaRepository likes;
    private final CommonEventPublisher events;

    /*
     * 이미 좋아요했으면 아무것도 바꾸지 않고 성공한다. 새 좋아요이고 태그 소유자가 아니면 LIKE 알림을 보낸다.
     * 사전 확인 뒤 태그가 삭제되거나 PRIVATE이 되면 조건부 UPDATE가 0행이므로 USER_TAG_NOT_FOUND로 롤백한다.
     */
    @Transactional
    public UserTagLikeStatus like(Long userId, Long userTagId) {
        UserEntity user = activeUserWriteGuard.lock(userId);
        UserTagEntity userTag = publicUserTagGuard.get(userTagId);
        if (likes.existsByUser_UserIdAndUserTag_UserTagId(userId, userTagId)) {
            return new UserTagLikeStatus(true, userTag.getLikeCount());
        }
        if (userTagRepository.increaseLikeCountIf(userTagId, UserTagVisibility.PUBLIC) == 0) {
            throw new CustomException(ExceptionCode.USER_TAG_NOT_FOUND);
        }
        // IDENTITY 생성이라 save 시점에 insert한다. 동시 중복은 DB unique가 막고 증가분도 함께 롤백된다.
        likes.save(UserTagLikeEntity.of(user, userTag));
        if (!userTag.isOwnedBy(userId)) {
            events.onUserTagEvent(user.toUser(), userTag.getOwner().getUserId(), userTagId, NotificationType.LIKE);
        }
        return new UserTagLikeStatus(true, currentLikeCount(userTagId));
    }

    /*
     * 좋아요가 없으면 아무것도 바꾸지 않고 성공한다. 좋아요 행이 있으면 visibility와 무관하게 수를 줄여
     * 저장된 좋아요 수와 행 수를 맞춘다.
     */
    @Transactional
    public UserTagLikeStatus unlike(Long userId, Long userTagId) {
        activeUserWriteGuard.lock(userId);
        UserTagEntity userTag = publicUserTagGuard.get(userTagId);
        if (!likes.existsByUser_UserIdAndUserTag_UserTagId(userId, userTagId)) {
            return new UserTagLikeStatus(false, userTag.getLikeCount());
        }
        if (userTagRepository.addLikeCount(userTagId, -1) == 0) {
            // 0 미만 방지 조건에 걸렸거나 태그가 그사이 삭제됐다. 삭제됐으면 아래 조회에서 NOT_FOUND다.
            currentLikeCount(userTagId);
        }
        likes.deleteByUserIdAndUserTagId(userId, userTagId);
        return new UserTagLikeStatus(false, currentLikeCount(userTagId));
    }

    private long currentLikeCount(Long userTagId) {
        return userTagRepository.findLikeCountByUserTagId(userTagId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));
    }
}
