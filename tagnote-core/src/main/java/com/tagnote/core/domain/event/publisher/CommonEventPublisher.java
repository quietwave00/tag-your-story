package com.tagnote.core.domain.event.publisher;

import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.notification.adaptor.NotificationAdaptor;
import com.tagnote.core.domain.notification.service.Notification;
import com.tagnote.core.domain.user.service.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CommonEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    /*
     * 태그(컬렉션) 댓글·좋아요 알림 이벤트를 발행한다. 기존 흐름대로 커밋 후 저장·전송한다.
     */
    public void onUserTagEvent(User publisher, Long ownerUserId, Long userTagId, NotificationType type) {
        Notification notification = Notification.forUserTag(publisher, ownerUserId, userTagId, type);
        eventPublisher.publishEvent(NotificationAdaptor.of(notification));
    }
}
