package com.tagnote.core.domain.like;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Objects;

/*
 * 태그(컬렉션) 좋아요(COLLECTION-003, ADR-040). 사용자당 태그 1건이며 DB unique가 최종 방어선이다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "user_tag_like",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_tag_like_user_tag",
                columnNames = {"user_id", "user_tag_id"}
        ),
        indexes = {
                @Index(name = "idx_user_tag_like_user_created", columnList = "user_id,created_at"),
                @Index(name = "idx_user_tag_like_tag", columnList = "user_tag_id")
        }
)
public class UserTagLikeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userTagLikeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_tag_id", nullable = false)
    private UserTagEntity userTag;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private UserTagLikeEntity(UserEntity user, UserTagEntity userTag) {
        this.user = Objects.requireNonNull(user, "Like user must not be null");
        this.userTag = Objects.requireNonNull(userTag, "Liked user tag must not be null");
    }

    @PrePersist
    private void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public static UserTagLikeEntity of(UserEntity user, UserTagEntity userTag) {
        return new UserTagLikeEntity(user, userTag);
    }
}
