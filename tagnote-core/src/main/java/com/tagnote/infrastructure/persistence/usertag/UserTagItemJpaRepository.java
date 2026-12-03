package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.UserTagItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserTagItemJpaRepository extends JpaRepository<UserTagItemEntity, Long> {

    @Query("""
            select i.userTag.userTagId
            from UserTagItemEntity i
            where i.savedCatalog.savedCatalogId = :savedCatalogId
            """)
    List<Long> findUserTagIdsBySavedCatalogId(@Param("savedCatalogId") Long savedCatalogId);

    @Query("""
            select i.userTag.userTagId
            from UserTagItemEntity i
            where i.savedCatalog.savedCatalogId = :savedCatalogId
              and i.userTag.userTagId in :userTagIds
            """)
    List<Long> findLinkedUserTagIds(
            @Param("savedCatalogId") Long savedCatalogId,
            @Param("userTagIds") Collection<Long> userTagIds
    );

    @Query("""
            select i
            from UserTagItemEntity i
            join fetch i.savedCatalog
            where i.userTag.userTagId = :userTagId
              and i.savedCatalog.savedCatalogId = :savedCatalogId
            """)
    Optional<UserTagItemEntity> findItem(
            @Param("userTagId") Long userTagId,
            @Param("savedCatalogId") Long savedCatalogId
    );

    long countBySavedCatalog_SavedCatalogId(Long savedCatalogId);
}
