package com.tagnote.domain.comment;

import com.tagnote.core.domain.comment.CommentStatus;
import com.tagnote.core.domain.comment.UserTagCommentEntity;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTagCommentEntityTest {

    private final UserEntity author = UserEntity.builder().userId(1L).build();
    private final UserTagEntity userTag = UserTagEntity.builder().userTagId(10L).owner(author).name("출근길").build();

    @Test
    void 최상위_댓글은_게시_상태로_만들고_대댓글을_받을_수_있다() {
        UserTagCommentEntity comment = UserTagCommentEntity.create(userTag, author, "본문");

        assertThat(comment.getStatus()).isEqualTo(CommentStatus.POST);
        assertThat(comment.isTopLevel()).isTrue();
        assertThat(comment.canReceiveReply()).isTrue();
        assertThat(comment.belongsTo(10L)).isTrue();
        assertThat(comment.isWrittenBy(1L)).isTrue();
        assertThat(comment.isWrittenBy(2L)).isFalse();
    }

    @Test
    void 대댓글은_부모와_같은_태그에_1단계로만_단다() {
        UserTagCommentEntity parent = UserTagCommentEntity.create(userTag, author, "부모");
        UserTagCommentEntity reply = UserTagCommentEntity.reply(parent, author, "답글");

        assertThat(reply.getParent()).isSameAs(parent);
        assertThat(reply.getUserTag()).isSameAs(userTag);
        assertThat(reply.canReceiveReply()).isFalse();
        assertThatThrownBy(() -> UserTagCommentEntity.reply(reply, author, "답글의 답글"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 지운_댓글에는_대댓글을_달_수_없고_수정이나_다시_삭제할_수_없다() {
        UserTagCommentEntity comment = UserTagCommentEntity.create(userTag, author, "본문");

        comment.remove();

        assertThat(comment.getStatus()).isEqualTo(CommentStatus.REMOVAL);
        assertThat(comment.isPosted()).isFalse();
        assertThatThrownBy(() -> UserTagCommentEntity.reply(comment, author, "답글"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> comment.edit("수정")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(comment::remove).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 게시_상태_댓글은_본문을_수정한다() {
        UserTagCommentEntity comment = UserTagCommentEntity.create(userTag, author, "본문");

        comment.edit("수정");

        assertThat(comment.getContent()).isEqualTo("수정");
    }

    @Test
    void 공백이나_255자를_넘는_본문은_거부한다() {
        assertThatThrownBy(() -> UserTagCommentEntity.create(userTag, author, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UserTagCommentEntity.create(userTag, author, "a".repeat(256)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(UserTagCommentEntity.create(userTag, author, "a".repeat(255)).getContent()).hasSize(255);
    }
}
