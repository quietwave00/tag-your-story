package com.tagnote.infrastructure.persistence.comment;

import com.tagnote.core.domain.comment.CommentStatus;
import com.tagnote.core.domain.comment.UserTagCommentEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserTagCommentJpaRepository extends JpaRepository<UserTagCommentEntity, Long> {

    /*
     * 댓글 행 잠금. 작성자의 수정·삭제에서 사용자 행(ActiveUserWriteGuard) 다음에 잡는다(ADR-040).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from UserTagCommentEntity c where c.userTagCommentId = :commentId")
    Optional<UserTagCommentEntity> findByIdForUpdate(@Param("commentId") Long commentId);

    /*
     * 태그의 게시 상태 최상위 댓글. 작성자를 함께 읽고 최신순(작성 시각 desc, id desc)으로 정렬한다.
     */
    @Query(value = """
            select c
            from UserTagCommentEntity c
            join fetch c.author
            where c.userTag.userTagId = :userTagId
              and c.parent is null
              and c.status = :status
            order by c.createdAt desc, c.userTagCommentId desc
            """, countQuery = """
            select count(c)
            from UserTagCommentEntity c
            where c.userTag.userTagId = :userTagId
              and c.parent is null
              and c.status = :status
            """)
    Page<UserTagCommentEntity> findTopLevelComments(@Param("userTagId") Long userTagId,
                                                    @Param("status") CommentStatus status, Pageable pageable);

    /*
     * 부모 댓글의 게시 상태 대댓글. 작성자를 함께 읽고 작성순(작성 시각 asc, id asc)으로 정렬한다.
     */
    @Query(value = """
            select c
            from UserTagCommentEntity c
            join fetch c.author
            where c.parent.userTagCommentId = :parentId
              and c.status = :status
            order by c.createdAt asc, c.userTagCommentId asc
            """, countQuery = """
            select count(c)
            from UserTagCommentEntity c
            where c.parent.userTagCommentId = :parentId
              and c.status = :status
            """)
    Page<UserTagCommentEntity> findReplies(@Param("parentId") Long parentId,
                                           @Param("status") CommentStatus status, Pageable pageable);

    @Query("""
            select new com.tagnote.infrastructure.persistence.comment.CommentReplyCountRow(
                c.parent.userTagCommentId, count(c))
            from UserTagCommentEntity c
            where c.parent.userTagCommentId in :parentIds
              and c.status = :status
            group by c.parent.userTagCommentId
            """)
    List<CommentReplyCountRow> countRepliesByParentIds(@Param("parentIds") Collection<Long> parentIds,
                                                       @Param("status") CommentStatus status);

    /*
     * 화면에 보이는 댓글 수: 게시 상태의 최상위 댓글과, 부모가 게시 상태인 게시 상태 대댓글의 합.
     */
    @Query("""
            select count(c)
            from UserTagCommentEntity c
            left join c.parent p
            where c.userTag.userTagId = :userTagId
              and c.status = :status
              and (p is null or p.status = :status)
            """)
    long countVisibleComments(@Param("userTagId") Long userTagId, @Param("status") CommentStatus status);

    /*
     * 태그 삭제용 bulk delete. self FK 때문에 대댓글을 먼저, 최상위 댓글을 나중에 지운다.
     */
    @Modifying
    @Query("delete from UserTagCommentEntity c where c.userTag.userTagId = :userTagId and c.parent is not null")
    int deleteRepliesByUserTagId(@Param("userTagId") Long userTagId);

    @Modifying
    @Query("delete from UserTagCommentEntity c where c.userTag.userTagId = :userTagId and c.parent is null")
    int deleteTopLevelByUserTagId(@Param("userTagId") Long userTagId);
}
