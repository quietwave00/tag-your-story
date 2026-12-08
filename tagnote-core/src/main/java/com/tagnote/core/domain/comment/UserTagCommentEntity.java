package com.tagnote.core.domain.comment;

import com.tagnote.core.domain.BaseTime;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;

/*
 * 태그(컬렉션) 댓글(COLLECTION-003, ADR-040). 기존 Board 댓글 규칙을 따른다:
 * 대댓글은 최상위 댓글에만 1단계로 달고, 삭제는 REMOVAL 상태로 바꾸는 소프트 삭제다.
 * 역방향 children 컬렉션은 두지 않는다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "user_tag_comment",
        indexes = {
                @Index(name = "idx_user_tag_comment_tag_parent_created", columnList = "user_tag_id,parent_id,created_at"),
                @Index(name = "idx_user_tag_comment_parent", columnList = "parent_id")
        }
)
public class UserTagCommentEntity extends BaseTime {

    public static final int MAX_CONTENT_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userTagCommentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_tag_id", nullable = false)
    private UserTagEntity userTag;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity author;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private UserTagCommentEntity parent;

    @Column(nullable = false, length = MAX_CONTENT_LENGTH)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CommentStatus status;

    private UserTagCommentEntity(UserTagEntity userTag, UserEntity author, UserTagCommentEntity parent, String content) {
        this.userTag = Objects.requireNonNull(userTag, "Comment user tag must not be null");
        this.author = Objects.requireNonNull(author, "Comment author must not be null");
        this.parent = parent;
        this.content = validateContent(content);
        this.status = CommentStatus.POST;
    }

    /*
     * 비즈니스 로직
     */
    public static UserTagCommentEntity create(UserTagEntity userTag, UserEntity author, String content) {
        return new UserTagCommentEntity(userTag, author, null, content);
    }

    /*
     * 대댓글은 게시 상태의 최상위 댓글에만 달 수 있고, 부모와 같은 태그에 속한다.
     */
    public static UserTagCommentEntity reply(UserTagCommentEntity parent, UserEntity author, String content) {
        Objects.requireNonNull(parent, "Reply parent must not be null");
        if (!parent.canReceiveReply()) {
            throw new IllegalArgumentException("Reply parent must be a posted top-level comment");
        }
        return new UserTagCommentEntity(parent.getUserTag(), author, parent, content);
    }

    public boolean isTopLevel() {
        return parent == null;
    }

    public boolean isPosted() {
        return status == CommentStatus.POST;
    }

    public boolean canReceiveReply() {
        return isTopLevel() && isPosted();
    }

    public boolean isWrittenBy(Long userId) {
        return author != null && Objects.equals(author.getUserId(), userId);
    }

    public boolean belongsTo(Long userTagId) {
        return userTag != null && Objects.equals(userTag.getUserTagId(), userTagId);
    }

    public void edit(String content) {
        requirePosted();
        this.content = validateContent(content);
    }

    public void remove() {
        requirePosted();
        this.status = CommentStatus.REMOVAL;
    }

    private void requirePosted() {
        if (!isPosted()) {
            throw new IllegalStateException("Removed comment cannot be changed");
        }
    }

    private static String validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Comment content must not be blank");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("Comment content must be at most " + MAX_CONTENT_LENGTH + " characters");
        }
        return content;
    }
}
