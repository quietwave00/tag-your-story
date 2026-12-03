package com.tagnote.core.domain.usertag.repository;

import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemCountRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserTagRepository extends JpaRepository<UserTagEntity, Long> {

    List<UserTagEntity> findAllByOwner_UserIdAndNameIn(Long ownerUserId, List<String> names);

    boolean existsByOwner_UserIdAndNameAndUserTagIdNot(Long ownerUserId, String name, Long userTagId);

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
