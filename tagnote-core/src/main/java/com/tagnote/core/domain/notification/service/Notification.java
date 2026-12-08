package com.tagnote.core.domain.notification.service;

import com.tagnote.core.domain.notification.NotificationEntity;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.user.service.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    private Long notificationId;

    private User publisher;

    private User subscriber;

    private NotificationType type;

    private String contentId;

    private Boolean isRead;

    /*
     * 태그(컬렉션) 댓글·좋아요 알림(COLLECTION-003). 수신자는 태그 소유자, contentId는 태그 ID다.
     */
    public static Notification forUserTag(User publisher, Long ownerUserId, Long userTagId, NotificationType type) {
        return Notification.builder()
                .publisher(publisher)
                .subscriber(User.builder().userId(ownerUserId).build())
                .type(type)
                .contentId(String.valueOf(userTagId))
                .isRead(false)
                .build();
    }

    /*
     * 형변환
     */
    public NotificationEntity toEntity() {
        return NotificationEntity.builder()
                .notificationId(this.notificationId)
                .publisher(this.publisher.toEntity())
                .subscriber(this.subscriber.toEntity())
                .type(this.type)
                .contentId(this.contentId)
                .isRead(this.isRead)
                .build();
    }
}
