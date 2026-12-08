package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.domain.catalog.track.TrackArtistEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TrackArtistJpaRepository extends JpaRepository<TrackArtistEntity, Long> {

    @EntityGraph(attributePaths = "artist")
    List<TrackArtistEntity> findAllByTrackTrackIdOrderByPositionAsc(Long trackId);

    @Query("""
            select new com.tagnote.infrastructure.persistence.catalog.CatalogArtistNameRow(ta.track.trackId, a.name)
            from TrackArtistEntity ta
            join ta.artist a
            where ta.track.trackId in :trackIds
            order by ta.track.trackId, ta.position
            """)
    List<CatalogArtistNameRow> findArtistNamesByTrackIds(@Param("trackIds") Collection<Long> trackIds);
}
