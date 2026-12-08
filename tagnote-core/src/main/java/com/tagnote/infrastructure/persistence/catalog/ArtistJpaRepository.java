package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.domain.catalog.artist.ArtistEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArtistJpaRepository extends JpaRepository<ArtistEntity, Long> {

    List<ArtistEntity> findAllBySpotifyIdIn(Collection<String> spotifyIds);

    Optional<ArtistEntity> findBySpotifyId(String spotifyId);
}
