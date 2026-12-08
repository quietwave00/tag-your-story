package com.tagnote.application.like;

import com.tagnote.application.like.model.UserTagLikeStatus;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserTagLikeCommandServiceTest {

    private final UserTagLikeTransactionalWriter writer = mock(UserTagLikeTransactionalWriter.class);
    private final UserTagLikeQueryService queryService = mock(UserTagLikeQueryService.class);
    private final UserTagLikeCommandService service = new UserTagLikeCommandService(writer, queryService);

    @Test
    void 좋아요는_쓰기_트랜잭션_결과를_반환한다() {
        when(writer.like(1L, 10L)).thenReturn(new UserTagLikeStatus(true, 4L));

        assertThat(service.like(1L, 10L)).isEqualTo(new UserTagLikeStatus(true, 4L));
        verifyNoInteractions(queryService);
    }

    @Test
    void 동시_중복_좋아요가_unique에_막히면_롤백된_뒤_좋아요한_상태로_성공한다() {
        ConstraintViolationException violation = mock(ConstraintViolationException.class);
        when(violation.getConstraintName()).thenReturn("PUBLIC.UK_USER_TAG_LIKE_USER_TAG_INDEX_1");
        when(writer.like(1L, 10L)).thenThrow(new DataIntegrityViolationException("duplicate", violation));
        when(queryService.getStatus(1L, 10L)).thenReturn(new UserTagLikeStatus(true, 3L));

        assertThat(service.like(1L, 10L)).isEqualTo(new UserTagLikeStatus(true, 3L));
    }

    @Test
    void 좋아요_unique가_아닌_무결성_오류는_그대로_던진다() {
        ConstraintViolationException violation = mock(ConstraintViolationException.class);
        when(violation.getConstraintName()).thenReturn("FK_USER_TAG_LIKE_USER_TAG");
        DataIntegrityViolationException failure = new DataIntegrityViolationException("fk", violation);
        when(writer.like(1L, 10L)).thenThrow(failure);

        assertThatThrownBy(() -> service.like(1L, 10L)).isSameAs(failure);
        verifyNoInteractions(queryService);
    }
}
