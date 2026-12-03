package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@TestConfiguration
@EntityScan(basePackageClasses = {
        UserEntity.class, UserTagEntity.class, AlbumEntity.class, ArtistEntity.class, TrackEntity.class
})
@EnableJpaRepositories(basePackageClasses = {
        UserTagRepository.class, SavedCatalogJpaRepository.class, TrackJpaRepository.class
})
public class UserTagCollectionJpaTestConfiguration {
}
