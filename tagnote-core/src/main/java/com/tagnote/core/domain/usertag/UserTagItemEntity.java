package com.tagnote.core.domain.usertag;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Objects;

/*
 * 컬렉션(UserTag)과 저장 카탈로그의 연결. 태그 소유자와 저장 카탈로그 소유자는 같아야 한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "user_tag_item",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_tag_item_tag_saved_catalog",
                columnNames = {"user_tag_id", "saved_catalog_id"}
        ),
        indexes = {
                @Index(name = "idx_user_tag_item_saved_catalog_tag", columnList = "saved_catalog_id,user_tag_id"),
                @Index(name = "idx_user_tag_item_tag_created", columnList = "user_tag_id,created_at")
        }
)
public class UserTagItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userTagItemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_tag_id", nullable = false)
    private UserTagEntity userTag;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "saved_catalog_id", nullable = false)
    private SavedCatalogEntity savedCatalog;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private UserTagItemEntity(UserTagEntity userTag, SavedCatalogEntity savedCatalog) {
        this.userTag = userTag;
        this.savedCatalog = savedCatalog;
    }

    @PrePersist
    private void onCreate() {
        createdAt = LocalDateTime.now();
    }

    /*
     * 연관관계 설정
     */
    public static UserTagItemEntity of(UserTagEntity userTag, SavedCatalogEntity savedCatalog) {
        if (userTag == null || savedCatalog == null || userTag.getOwner() == null || savedCatalog.getOwner() == null
                || !Objects.equals(userTag.getOwner().getUserId(), savedCatalog.getOwner().getUserId())) {
            throw new IllegalArgumentException("UserTag owner must match saved catalog owner");
        }
        return new UserTagItemEntity(userTag, savedCatalog);
    }
}
