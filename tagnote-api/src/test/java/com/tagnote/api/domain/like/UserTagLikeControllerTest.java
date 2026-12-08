package com.tagnote.api.domain.like;

import com.tagnote.api.auth.PrincipalDetails;
import com.tagnote.api.support.WebMvcMethodSecurityTestConfig;
import com.tagnote.application.like.UserTagLikeCommandService;
import com.tagnote.application.like.UserTagLikeQueryService;
import com.tagnote.application.like.model.LikedCollectionCard;
import com.tagnote.application.like.model.LikedCollectionPage;
import com.tagnote.application.like.model.UserTagLikeStatus;
import com.tagnote.application.usertag.model.CollectionPreviewItem;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserTagLikeController.class)
@Import(WebMvcMethodSecurityTestConfig.class)
class UserTagLikeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserTagLikeCommandService commandService;

    @MockBean
    private UserTagLikeQueryService queryService;

    @Test
    void 좋아요와_취소는_liked와_likeCount를_반환한다() throws Exception {
        when(commandService.like(7L, 11L)).thenReturn(new UserTagLikeStatus(true, 3L));
        when(commandService.unlike(7L, 11L)).thenReturn(new UserTagLikeStatus(false, 2L));

        mockMvc.perform(post("/api/user-tags/11/likes").with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.liked").value(true))
                .andExpect(jsonPath("$.response.likeCount").value(3));
        mockMvc.perform(delete("/api/user-tags/11/likes").with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.liked").value(false))
                .andExpect(jsonPath("$.response.likeCount").value(2));
    }

    @Test
    void 내_좋아요_여부를_조회한다() throws Exception {
        when(queryService.getStatus(7L, 11L)).thenReturn(new UserTagLikeStatus(true, 1L));

        mockMvc.perform(get("/api/user-tags/11/likes/me").with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.liked").value(true));
    }

    @Test
    void 좋아요_API는_인증이_없으면_차단된다() throws Exception {
        mockMvc.perform(post("/api/user-tags/11/likes")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/user-tags/11/likes")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/user-tags/11/likes/me")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/me/liked-collections")).andExpect(status().isForbidden());
        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void PRIVATE이나_없는_태그_좋아요는_USER_TAG_NOT_FOUND다() throws Exception {
        when(commandService.like(7L, 99L)).thenThrow(new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));

        mockMvc.perform(post("/api/user-tags/99/likes").with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_NOT_FOUND"))
                .andExpect(jsonPath("$.response.status").value(404));
    }

    @Test
    void 좋아요한_컬렉션은_카드와_totalCount를_반환하고_음수_page는_400이다() throws Exception {
        LocalDateTime likedAt = LocalDateTime.of(2026, 12, 4, 10, 0);
        when(queryService.getLikedCollections(7L, 1)).thenReturn(new LikedCollectionPage(List.of(
                new LikedCollectionCard(11L, "출근길", "탈퇴한 사용자", 3L, 9L, likedAt,
                        List.of(new CollectionPreviewItem(SavedCatalogSubjectType.TRACK, "spotify-track", "Track",
                                "https://img")))
        ), 9L));

        mockMvc.perform(get("/api/users/me/liked-collections").param("page", "1")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.totalCount").value(9))
                .andExpect(jsonPath("$.response.collections[0].userTagId").value(11))
                .andExpect(jsonPath("$.response.collections[0].ownerNickname").value("탈퇴한 사용자"))
                .andExpect(jsonPath("$.response.collections[0].likeCount").value(9))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].subjectType").value("TRACK"));

        mockMvc.perform(get("/api/users/me/liked-collections").param("page", "-1")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isBadRequest());
    }
}
