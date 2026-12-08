package com.tagnote.application.like;

import com.tagnote.application.like.model.LikedCollectionCard;
import com.tagnote.application.like.model.LikedCollectionPage;
import com.tagnote.application.like.model.UserTagLikeStatus;
import com.tagnote.application.usertag.CollectionQueryService;
import com.tagnote.application.usertag.PublicUserTagGuard;
import com.tagnote.application.usertag.model.CollectionSummaries;
import com.tagnote.core.domain.like.UserTagLikeEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.infrastructure.persistence.like.UserTagLikeJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/*
 * 태그 좋아요 조회(COLLECTION-003). PUBLIC 태그만 대상이다. PRIVATE으로 바뀐 태그의 좋아요는 숨기고,
 * PUBLIC으로 돌아오면 그대로 보인다(ADR-040).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserTagLikeQueryService {

    public static final int PAGE_SIZE = 8;

    private final PublicUserTagGuard publicUserTagGuard;
    private final UserTagLikeJpaRepository likes;
    private final CollectionQueryService collectionQueryService;

    public UserTagLikeStatus getStatus(Long userId, Long userTagId) {
        UserTagEntity userTag = publicUserTagGuard.get(userTagId);
        return new UserTagLikeStatus(likes.existsByUser_UserIdAndUserTag_UserTagId(userId, userTagId),
                userTag.getLikeCount());
    }

    /*
     * 내가 좋아요한 PUBLIC 컬렉션을 좋아요 최신순(동률은 좋아요 id desc)으로 반환한다.
     * SELECT는 카드 페이지 1, count 1, 항목 수 1, 미리보기 1로 카드 수와 무관하다.
     */
    public LikedCollectionPage getLikedCollections(Long userId, int page) {
        Page<UserTagLikeEntity> result = likes.findLikedCollections(
                userId, UserTagVisibility.PUBLIC, PageRequest.of(page, PAGE_SIZE)
        );
        if (result.isEmpty()) {
            return new LikedCollectionPage(List.of(), result.getTotalElements());
        }
        CollectionSummaries summaries = collectionQueryService.summarize(
                result.stream().map(like -> like.getUserTag().getUserTagId()).toList()
        );
        List<LikedCollectionCard> cards = result.stream().map(like -> {
            UserTagEntity userTag = like.getUserTag();
            return new LikedCollectionCard(
                    userTag.getUserTagId(),
                    userTag.getName(),
                    userTag.getOwner().getDisplayNickname(),
                    summaries.itemCount(userTag.getUserTagId()),
                    userTag.getVisibleLikeCount(),
                    like.getCreatedAt(),
                    summaries.previewItems(userTag.getUserTagId())
            );
        }).toList();
        return new LikedCollectionPage(cards, result.getTotalElements());
    }
}
