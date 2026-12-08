package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.comment.UserTagCommentEntity;
import com.tagnote.core.domain.like.UserTagLikeEntity;
import com.tagnote.core.domain.notification.NotificationEntity;
import com.tagnote.core.domain.notification.repository.NotificationRepository;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.repository.UserRepository;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.comment.UserTagCommentJpaRepository;
import com.tagnote.infrastructure.persistence.like.UserTagLikeJpaRepository;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/*
 * 태그 댓글·좋아요·삭제 JPA 테스트(COLLECTION-003).
 */
@TestConfiguration
@EntityScan(basePackageClasses = {
        UserEntity.class, UserTagEntity.class, AlbumEntity.class, ArtistEntity.class, TrackEntity.class,
        UserTagCommentEntity.class, UserTagLikeEntity.class, NotificationEntity.class
})
@EnableJpaRepositories(basePackageClasses = {
        UserRepository.class, UserTagRepository.class, SavedCatalogJpaRepository.class, TrackJpaRepository.class,
        UserTagCommentJpaRepository.class, UserTagLikeJpaRepository.class, NotificationRepository.class
})
public class UserTagReactionJpaTestConfiguration {
}
