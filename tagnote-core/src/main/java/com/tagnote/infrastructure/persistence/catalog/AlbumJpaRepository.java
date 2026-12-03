package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.domain.catalog.album.AlbumEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AlbumJpaRepository extends JpaRepository<AlbumEntity, Long> {

    @org.springframework.data.jpa.repository.Query(value = "select album_id from album where album_id = :id for update", nativeQuery = true)
    Long lockForTagResolution(@org.springframework.data.repository.query.Param("id") long id);

    Optional<AlbumEntity> findBySpotifyId(String spotifyId);
}
