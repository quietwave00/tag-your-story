package com.tagnote.application.like;

import com.tagnote.application.like.model.UserTagLikeStatus;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/*
 * 태그 좋아요·취소 유스케이스(멱등). 쓰기 트랜잭션은 UserTagLikeTransactionalWriter가 맡는다.
 * 사용자 행 잠금을 우회한 동시 중복 insert가 DB unique에 막히면 그 트랜잭션은 롤백되어 좋아요 수가 늘지 않고,
 * 여기서 이미 좋아요한 상태로 성공 응답한다.
 */
@Service
@RequiredArgsConstructor
public class UserTagLikeCommandService {

    static final String LIKE_UNIQUE_CONSTRAINT = "uk_user_tag_like_user_tag";

    private final UserTagLikeTransactionalWriter writer;
    private final UserTagLikeQueryService queryService;

    public UserTagLikeStatus like(Long userId, Long userTagId) {
        try {
            return writer.like(userId, userTagId);
        } catch (DataIntegrityViolationException failure) {
            if (!isLikeUniqueConflict(failure)) {
                throw failure;
            }
            return queryService.getStatus(userId, userTagId);
        }
    }

    public UserTagLikeStatus unlike(Long userId, Long userTagId) {
        return writer.unlike(userId, userTagId);
    }

    private boolean isLikeUniqueConflict(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String name = violation.getConstraintName();
                return name != null && name.toLowerCase(Locale.ROOT).contains(LIKE_UNIQUE_CONSTRAINT);
            }
        }
        return false;
    }
}
