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
import org.hibernate.annotations.DynamicUpdate;

import java.util.Objects;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@DynamicUpdate
@Table(
        name = "user_tag",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_tag_owner_name",
                columnNames = {"user_id", "name"}
        ),
        indexes = {
                @Index(name = "idx_user_tag_name_owner", columnList = "name,user_id"),
                @Index(name = "idx_user_tag_like_count", columnList = "like_count")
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
     * 비정규화 좋아요 수. 증감은 Repository의 원자적 UPDATE로만 한다(COLLECTION-003, ADR-040).
     * 좋아요 쓰기는 태그 행을 미리 잠그지 않으므로, 이름·visibility 변경이 읽어 둔 옛 값을 덮어쓰지 않도록
     * @DynamicUpdate로 바뀐 컬럼만 UPDATE한다.
     */
    @Builder.Default
    @ColumnDefault("0")
    @Column(name = "like_count", nullable = false)
    private long likeCount = 0L;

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

    public boolean isPublic() {
        return visibility == UserTagVisibility.PUBLIC;
    }

    /*
     * PRIVATE 태그의 좋아요는 숨기므로 공개 좋아요 수는 0이다. 저장된 값은 PUBLIC으로 돌아오면 그대로 복구된다.
     */
    public long getVisibleLikeCount() {
        return isPublic() ? likeCount : 0L;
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
