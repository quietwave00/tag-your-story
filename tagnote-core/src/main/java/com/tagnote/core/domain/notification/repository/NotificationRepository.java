package com.tagnote.core.domain.notification.repository;

import com.tagnote.core.domain.notification.NotificationEntity;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.user.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    Optional<NotificationEntity> findByNotificationId(Long notificationId);

    Optional<Page<NotificationEntity>> findBySubscriberOrderByCreatedAtDesc(UserEntity userEntity, PageRequest pageRequest);

    int countBySubscriber(UserEntity user);

    List<NotificationEntity> findBySubscriber(UserEntity toEntity);

    @Modifying
    @Query("UPDATE NotificationEntity n set n.isRead = true where n.subscriber = :userEntity and n.isRead <> true")
    void updateIsReadBySubscriber(UserEntity userEntity);

    /*
     * 태그 삭제용 bulk delete(COLLECTION-003). 태그 댓글·좋아요 알림의 수신자는 태그 소유자이고 contentId는 태그 ID다.
     */
    @Modifying
    @Query("""
            delete from NotificationEntity n
            where n.subscriber.userId = :subscriberId
              and n.contentId = :contentId
              and n.type in :types
            """)
    int deleteBySubscriberAndContent(@Param("subscriberId") Long subscriberId,
                                     @Param("contentId") String contentId,
                                     @Param("types") Collection<NotificationType> types);
}
