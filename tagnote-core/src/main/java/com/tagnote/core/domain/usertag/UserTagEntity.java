package com.tagnote.core.domain.usertag;

import com.tagnote.core.domain.BaseTime;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.service.UserTag;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.util.Objects;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
        name = "user_tag",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_tag_owner_name",
                columnNames = {"user_id", "name"}
        ),
        indexes = {
                @Index(name = "idx_user_tag_name_owner", columnList = "name,user_id")
        }
)
public class UserTagEntity extends BaseTime {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userTagId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity owner;

    @Column(nullable = false)
    private String name;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'PUBLIC'")
    @Column(nullable = false, length = 10)
    private UserTagVisibility visibility = UserTagVisibility.PUBLIC;

    /*
     * 형변환
     */
    public UserTag toUserTag() {
        return UserTag.builder()
                .userTagId(this.getUserTagId())
                .ownerUserId(this.getOwner().getUserId())
                .name(this.getName())
                .build();
    }


    /*
     * 비즈니스 로직
     */
    public static UserTagEntity create(UserEntity owner, String name) {
        return create(owner, name, UserTagVisibility.PUBLIC);
    }

    public static UserTagEntity create(UserEntity owner, String name, UserTagVisibility visibility) {
        return builder()
                .owner(owner)
                .name(name)
                .visibility(visibility == null ? UserTagVisibility.PUBLIC : visibility)
                .build();
    }

    public boolean isOwnedBy(Long userId) {
        return owner != null && Objects.equals(owner.getUserId(), userId);
    }

    public void rename(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User tag name must not be blank");
        }
        this.name = name;
    }

    public void changeVisibility(UserTagVisibility visibility) {
        this.visibility = Objects.requireNonNull(visibility, "User tag visibility must not be null");
    }
}
