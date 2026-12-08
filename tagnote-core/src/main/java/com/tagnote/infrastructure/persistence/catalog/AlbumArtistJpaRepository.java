package com.tagnote.infrastructure.persistence.catalog;

import com.tagnote.domain.catalog.album.AlbumArtistEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AlbumArtistJpaRepository extends JpaRepository<AlbumArtistEntity, Long> {

    @EntityGraph(attributePaths = "artist")
    List<AlbumArtistEntity> findAllByAlbumAlbumIdOrderByPositionAsc(Long albumId);

    @Query("""
            select new com.tagnote.infrastructure.persistence.catalog.CatalogArtistNameRow(aa.album.albumId, a.name)
            from AlbumArtistEntity aa
            join aa.artist a
            where aa.album.albumId in :albumIds
            order by aa.album.albumId, aa.position
            """)
    List<CatalogArtistNameRow> findArtistNamesByAlbumIds(@Param("albumIds") Collection<Long> albumIds);
}
