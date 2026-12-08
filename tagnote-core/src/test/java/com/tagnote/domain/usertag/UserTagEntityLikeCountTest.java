package com.tagnote.domain.usertag;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTagEntityLikeCountTest {

    @Test
    void 새_태그의_좋아요_수는_0이다() {
        UserTagEntity tag = UserTagEntity.create(UserEntity.builder().userId(1L).build(), "출근길");

        assertThat(tag.getLikeCount()).isZero();
        assertThat(tag.isPublic()).isTrue();
    }

    @Test
    void PRIVATE_태그는_공개_좋아요_수를_0으로_숨기고_PUBLIC으로_돌아오면_복구한다() {
        UserTagEntity tag = UserTagEntity.builder()
                .owner(UserEntity.builder().userId(1L).build())
                .name("출근길")
                .likeCount(3L)
                .build();

        tag.changeVisibility(UserTagVisibility.PRIVATE);
        assertThat(tag.isPublic()).isFalse();
        assertThat(tag.getVisibleLikeCount()).isZero();
        assertThat(tag.getLikeCount()).isEqualTo(3L);

        tag.changeVisibility(UserTagVisibility.PUBLIC);
        assertThat(tag.getVisibleLikeCount()).isEqualTo(3L);
    }
}
