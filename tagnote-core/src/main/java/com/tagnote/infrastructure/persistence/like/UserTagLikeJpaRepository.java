package com.tagnote.infrastructure.persistence.like;

import com.tagnote.core.domain.like.UserTagLikeEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserTagLikeJpaRepository extends JpaRepository<UserTagLikeEntity, Long> {

    boolean existsByUser_UserIdAndUserTag_UserTagId(Long userId, Long userTagId);

    @Modifying
    @Query("delete from UserTagLikeEntity l where l.user.userId = :userId and l.userTag.userTagId = :userTagId")
    int deleteByUserIdAndUserTagId(@Param("userId") Long userId, @Param("userTagId") Long userTagId);

    /*
     * 태그 삭제용 bulk delete.
     */
    @Modifying
    @Query("delete from UserTagLikeEntity l where l.userTag.userTagId = :userTagId")
    int deleteByUserTagId(@Param("userTagId") Long userTagId);

    /*
     * 내가 좋아요한 컬렉션. 지정한 visibility(PUBLIC)의 태그만, 태그·소유자를 함께 읽어 좋아요 최신순으로 정렬한다.
     */
    @Query(value = """
            select l
            from UserTagLikeEntity l
            join fetch l.userTag t
            join fetch t.owner
            where l.user.userId = :userId
              and t.visibility = :visibility
            order by l.createdAt desc, l.userTagLikeId desc
            """, countQuery = """
            select count(l)
            from UserTagLikeEntity l
            join l.userTag t
            where l.user.userId = :userId
              and t.visibility = :visibility
            """)
    Page<UserTagLikeEntity> findLikedCollections(@Param("userId") Long userId,
                                                 @Param("visibility") UserTagVisibility visibility,
                                                 Pageable pageable);
}
