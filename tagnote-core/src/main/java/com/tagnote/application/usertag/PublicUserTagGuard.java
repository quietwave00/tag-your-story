package com.tagnote.application.usertag;

import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/*
 * 댓글·좋아요 대상 태그 확인(ADR-040). PUBLIC 태그만 대상이며, PRIVATE 태그와 없는 태그는 소유자를 포함해
 * 모두 USER_TAG_NOT_FOUND로 존재를 숨긴다. 잠그지 않는 가벼운 사전 확인이다. 좋아요 수는 조건부 UPDATE가
 * 다시 확인하고, 댓글은 확인 직후의 상태 변경을 허용한다. 호출자의 트랜잭션 안에서 사용한다.
 */
@Component
@RequiredArgsConstructor
public class PublicUserTagGuard {

    private final UserTagRepository userTagRepository;

    public UserTagEntity get(Long userTagId) {
        UserTagEntity userTag = userTagRepository.findById(userTagId).orElse(null);
        if (userTag == null || !userTag.isPublic()) {
            throw new CustomException(ExceptionCode.USER_TAG_NOT_FOUND);
        }
        return userTag;
    }
}
