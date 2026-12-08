package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /*
     * 카탈로그가 저장된 태그 카드. 태그·소유자·저장 카탈로그(메모)를 한 번에 읽고, 그 태그에 저장된 시각 desc로 정렬한다.
     */
    @Query(value = """
            select i
            from UserTagItemEntity i
            join fetch i.userTag t
            join fetch t.owner
            join fetch i.savedCatalog s
            where s.subjectType = :subjectType
              and s.subjectId = :subjectId
              and t.visibility = :visibility
            order by i.createdAt desc, i.userTagItemId desc
            """, countQuery = """
            select count(i)
            from UserTagItemEntity i
            join i.userTag t
            join i.savedCatalog s
            where s.subjectType = :subjectType
              and s.subjectId = :subjectId
              and t.visibility = :visibility
            """)
    Page<UserTagItemEntity> findCollectionCardsBySubject(
            @Param("subjectType") SavedCatalogSubjectType subjectType,
            @Param("subjectId") Long subjectId,
            @Param("visibility") UserTagVisibility visibility,
            Pageable pageable
    );

    /*
     * 좋아요순 태그 카드(COLLECTION-003). 동률은 최신 저장순(저장 시각 desc, 저장 id desc)으로 깬다.
     */
    @Query(value = """
            select i
            from UserTagItemEntity i
            join fetch i.userTag t
            join fetch t.owner
            join fetch i.savedCatalog s
            where s.subjectType = :subjectType
              and s.subjectId = :subjectId
              and t.visibility = :visibility
            order by t.likeCount desc, i.createdAt desc, i.userTagItemId desc
            """, countQuery = """
            select count(i)
            from UserTagItemEntity i
            join i.userTag t
            join i.savedCatalog s
            where s.subjectType = :subjectType
              and s.subjectId = :subjectId
              and t.visibility = :visibility
            """)
    Page<UserTagItemEntity> findCollectionCardsBySubjectOrderByLike(
            @Param("subjectType") SavedCatalogSubjectType subjectType,
            @Param("subjectId") Long subjectId,
            @Param("visibility") UserTagVisibility visibility,
            Pageable pageable
    );

    @Query("""
            select count(i)
            from UserTagItemEntity i
            join i.userTag t
            join i.savedCatalog s
            where s.subjectType = :subjectType
              and s.subjectId = :subjectId
              and t.visibility = :visibility
            """)
    long countCollectionsBySubject(
            @Param("subjectType") SavedCatalogSubjectType subjectType,
            @Param("subjectId") Long subjectId,
            @Param("visibility") UserTagVisibility visibility
    );

    @Query("""
            select new com.tagnote.infrastructure.persistence.usertag.UserTagItemTotalRow(
                i.userTag.userTagId, count(i))
            from UserTagItemEntity i
            where i.userTag.userTagId in :userTagIds
            group by i.userTag.userTagId
            """)
    List<UserTagItemTotalRow> countItemsByUserTagIds(@Param("userTagIds") Collection<Long> userTagIds);

    /*
     * 태그 상세 항목. 저장 카탈로그와 Track/Album/Artist(Track은 소속 Album 커버 포함)를 한 번에 읽는다.
     */
    @Query(value = """
            select i
            from UserTagItemEntity i
            join fetch i.savedCatalog s
            left join fetch s.track tr
            left join fetch tr.album
            left join fetch s.album
            left join fetch s.artist
            where i.userTag.userTagId = :userTagId
            order by i.createdAt desc, i.userTagItemId desc
            """, countQuery = """
            select count(i)
            from UserTagItemEntity i
            where i.userTag.userTagId = :userTagId
            """)
    Page<UserTagItemEntity> findCollectionItems(@Param("userTagId") Long userTagId, Pageable pageable);

    @Query("""
            select i.savedCatalog.savedCatalogId
            from UserTagItemEntity i
            where i.userTag.userTagId = :userTagId
            """)
    List<Long> findSavedCatalogIdsByUserTagId(@Param("userTagId") Long userTagId);

    @Modifying
    @Query("delete from UserTagItemEntity i where i.userTag.userTagId = :userTagId")
    int deleteByUserTagId(@Param("userTagId") Long userTagId);
}
