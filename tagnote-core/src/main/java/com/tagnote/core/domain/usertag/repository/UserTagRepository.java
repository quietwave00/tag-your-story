package com.tagnote.core.domain.usertag.repository;

import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemCountRow;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserTagRepository extends JpaRepository<UserTagEntity, Long> {

    List<UserTagEntity> findAllByOwner_UserIdAndNameIn(Long ownerUserId, List<String> names);

    boolean existsByOwner_UserIdAndNameAndUserTagIdNot(Long ownerUserId, String name, Long userTagId);

    @Query("select t from UserTagEntity t join fetch t.owner where t.userTagId = :userTagId")
    Optional<UserTagEntity> findWithOwnerByUserTagId(@Param("userTagId") Long userTagId);

    /*
     * 태그 행 잠금. 태그 삭제가 사용자 행(ActiveUserWriteGuard) 다음에 잡는다(ADR-040).
     * 좋아요·댓글 쓰기는 이 잠금을 쓰지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from UserTagEntity t where t.userTagId = :userTagId")
    Optional<UserTagEntity> findByUserTagIdForUpdate(@Param("userTagId") Long userTagId);

    /*
     * 좋아요 수 원자 증감. 0 미만으로 내려가지 않는다.
     */
    @Modifying
    @Query("""
            update UserTagEntity t
            set t.likeCount = t.likeCount + :delta
            where t.userTagId = :userTagId
              and t.likeCount + :delta >= 0
            """)
    int addLikeCount(@Param("userTagId") Long userTagId, @Param("delta") long delta);

    /*
     * 좋아요 수 원자 증가. 태그가 지금 visibility일 때만 증가한다. 0을 반환하면 태그가 그사이 삭제되었거나
     * visibility가 바뀐 것이다. 이 UPDATE가 잡은 행 잠금은 커밋까지 유지된다.
     */
    @Modifying
    @Query("""
            update UserTagEntity t
            set t.likeCount = t.likeCount + 1
            where t.userTagId = :userTagId
              and t.visibility = :visibility
            """)
    int increaseLikeCountIf(@Param("userTagId") Long userTagId, @Param("visibility") UserTagVisibility visibility);

    /*
     * 영속성 컨텍스트를 거치지 않고 DB의 현재 좋아요 수를 읽는다.
     */
    @Query("select t.likeCount from UserTagEntity t where t.userTagId = :userTagId")
    Optional<Long> findLikeCountByUserTagId(@Param("userTagId") Long userTagId);

    @Query("""
            select new com.tagnote.infrastructure.persistence.usertag.UserTagItemCountRow(
                t.userTagId, t.name, t.visibility, count(i.userTagItemId))
            from UserTagEntity t
            left join UserTagItemEntity i on i.userTag = t
            where t.owner.userId = :ownerUserId
            group by t.userTagId, t.name, t.visibility
            order by t.userTagId desc
            """)
    List<UserTagItemCountRow> findItemCountsByOwner(@Param("ownerUserId") Long ownerUserId);
}
