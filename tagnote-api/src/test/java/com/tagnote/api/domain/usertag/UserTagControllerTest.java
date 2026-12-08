package com.tagnote.api.domain.usertag;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tagnote.api.auth.PrincipalDetails;
import com.tagnote.api.support.WebMvcMethodSecurityTestConfig;
import com.tagnote.application.usertag.UserTagDeletionService;
import com.tagnote.application.usertag.UserTagItemCommandService;
import com.tagnote.application.usertag.UserTagQueryService;
import com.tagnote.application.usertag.model.MyUserTag;
import com.tagnote.application.usertag.model.MyUserTags;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.application.usertag.model.SavedCatalogView;
import com.tagnote.application.usertag.model.SavedUserTag;
import com.tagnote.application.usertag.model.UpdateUserTagCommand;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import com.tagnote.application.usertag.model.UserTagItemSaveStatus;
import com.tagnote.application.usertag.model.UserTagView;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserTagController.class)
@Import(WebMvcMethodSecurityTestConfig.class)
class UserTagControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserTagItemCommandService commandService;

    @MockBean
    private UserTagQueryService queryService;

    @MockBean
    private UserTagDeletionService deletionService;

    @Test
    void 태그_삭제는_소유자_id와_태그_id를_전달한다() throws Exception {
        mockMvc.perform(delete("/api/user-tags/{userTagId}", 11L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(deletionService).delete(1L, 11L);
    }

    @Test
    void 태그_삭제는_인증이_없으면_차단된다() throws Exception {
        mockMvc.perform(delete("/api/user-tags/{userTagId}", 11L))
                .andExpect(status().isForbidden());
        verifyNoInteractions(deletionService);
    }

    @Test
    void 타인_태그_삭제는_USER_TAG_ACCESS_DENIED_403으로_응답한다() throws Exception {
        doThrow(new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED)).when(deletionService).delete(1L, 99L);

        mockMvc.perform(delete("/api/user-tags/{userTagId}", 99L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_ACCESS_DENIED"))
                .andExpect(jsonPath("$.response.status").value(403));
    }

    @Test
    void 카탈로그를_여러_태그에_저장하고_태그별_결과를_반환한다() throws Exception {
        when(commandService.save(any())).thenReturn(new UserTagItemSaveResult(100L, "메모", List.of(
                new SavedUserTag(11L, "출근길", UserTagVisibility.PUBLIC, UserTagItemSaveStatus.ALREADY_SAVED),
                new SavedUserTag(12L, "비밀", UserTagVisibility.PRIVATE, UserTagItemSaveStatus.CREATED)
        )));

        mockMvc.perform(post("/api/user-tags/items")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saveBody(
                                "TRACK", "spotify-track", "메모", List.of(11L),
                                List.of(Map.of("name", "비밀", "visibility", "PRIVATE"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.savedCatalogId").value(100))
                .andExpect(jsonPath("$.response.memo").value("메모"))
                .andExpect(jsonPath("$.response.userTags[0].result").value("ALREADY_SAVED"))
                .andExpect(jsonPath("$.response.userTags[1].visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.response.userTags[1].result").value("CREATED"));

        ArgumentCaptor<SaveUserTagItemCommand> captor = ArgumentCaptor.forClass(SaveUserTagItemCommand.class);
        verify(commandService).save(captor.capture());
        SaveUserTagItemCommand command = captor.getValue();
        assertThat(command.userId()).isEqualTo(1L);
        assertThat(command.subjectType()).isEqualTo(SavedCatalogSubjectType.TRACK);
        assertThat(command.userTagIds()).containsExactly(11L);
        assertThat(command.newUserTags()).singleElement().satisfies(spec -> {
            assertThat(spec.name()).isEqualTo("비밀");
            assertThat(spec.visibility()).isEqualTo(UserTagVisibility.PRIVATE);
        });
    }

    @Test
    void 저장은_인증이_없으면_차단된다() throws Exception {
        mockMvc.perform(post("/api/user-tags/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saveBody(
                                "TRACK", "spotify-track", null, List.of(11L), null))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(commandService);
    }

    @Test
    void 태그를_하나도_지정하지_않으면_400이다() throws Exception {
        assertSaveBadRequest(saveBody("TRACK", "spotify-track", null, List.of(), List.of()));
    }

    @Test
    void subjectType이나_spotifyId가_없으면_400이다() throws Exception {
        assertSaveBadRequest(saveBody(null, "spotify-track", null, List.of(11L), null));
        assertSaveBadRequest(saveBody("TRACK", " ", null, List.of(11L), null));
        assertSaveBadRequest(saveBody("PLAYLIST", "spotify-playlist", null, List.of(11L), null));
    }

    @Test
    void ARTIST도_저장_요청으로_허용하고_subjectType을_전달한다() throws Exception {
        when(commandService.save(any())).thenReturn(new UserTagItemSaveResult(200L, null, List.of(
                new SavedUserTag(11L, "최애", UserTagVisibility.PUBLIC, UserTagItemSaveStatus.CREATED)
        )));

        mockMvc.perform(post("/api/user-tags/items")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saveBody(
                                "ARTIST", "spotify-artist", null, List.of(11L), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.savedCatalogId").value(200));

        ArgumentCaptor<SaveUserTagItemCommand> captor = ArgumentCaptor.forClass(SaveUserTagItemCommand.class);
        verify(commandService).save(captor.capture());
        assertThat(captor.getValue().subjectType()).isEqualTo(SavedCatalogSubjectType.ARTIST);
        assertThat(captor.getValue().spotifyId()).isEqualTo("spotify-artist");
    }

    @Test
    void 내_태그_목록은_ARTIST_대상도_조회한다() throws Exception {
        when(queryService.getMyUserTags(1L, SavedCatalogSubjectType.ARTIST, "spotify-artist")).thenReturn(new MyUserTags(
                List.of(new MyUserTag(11L, "최애", UserTagVisibility.PUBLIC, 1L, true)),
                new SavedCatalogView(200L, null)
        ));

        mockMvc.perform(get("/api/users/me/user-tags")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .param("subjectType", "ARTIST")
                        .param("spotifyId", "spotify-artist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.userTags[0].saved").value(true))
                .andExpect(jsonPath("$.response.savedCatalog.savedCatalogId").value(200));
        verify(queryService).getMyUserTags(1L, SavedCatalogSubjectType.ARTIST, "spotify-artist");
    }

    @Test
    void 공백_태그_이름과_500자_초과_메모는_400이다() throws Exception {
        assertSaveBadRequest(saveBody("TRACK", "spotify-track", null, null, List.of(Map.of("name", " "))));
        assertSaveBadRequest(saveBody("TRACK", "spotify-track", "a".repeat(501), List.of(11L), null));
    }

    @Test
    void 타인_태그_저장은_USER_TAG_ACCESS_DENIED로_응답한다() throws Exception {
        when(commandService.save(any())).thenThrow(new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED));

        mockMvc.perform(post("/api/user-tags/items")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saveBody(
                                "ALBUM", "spotify-album", null, List.of(99L), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_ACCESS_DENIED"))
                .andExpect(jsonPath("$.response.status").value(403));
    }

    @Test
    void 내_태그_목록은_대상_카탈로그의_저장여부와_메모를_함께_반환한다() throws Exception {
        when(queryService.getMyUserTags(1L, SavedCatalogSubjectType.TRACK, "spotify-track")).thenReturn(new MyUserTags(
                List.of(new MyUserTag(12L, "비밀", UserTagVisibility.PRIVATE, 3L, true)),
                new SavedCatalogView(100L, "메모")
        ));

        mockMvc.perform(get("/api/users/me/user-tags")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .param("subjectType", "TRACK")
                        .param("spotifyId", "spotify-track"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.userTags[0].userTagId").value(12))
                .andExpect(jsonPath("$.response.userTags[0].visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.response.userTags[0].itemCount").value(3))
                .andExpect(jsonPath("$.response.userTags[0].saved").value(true))
                .andExpect(jsonPath("$.response.savedCatalog.savedCatalogId").value(100))
                .andExpect(jsonPath("$.response.savedCatalog.memo").value("메모"));
    }

    @Test
    void 내_태그_목록은_인증이_없으면_차단된다() throws Exception {
        mockMvc.perform(get("/api/users/me/user-tags"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(queryService);
    }

    @Test
    void 태그_수정은_이름과_visibility를_전달하고_중복이름은_409로_응답한다() throws Exception {
        when(commandService.updateUserTag(new UpdateUserTagCommand(1L, 11L, "퇴근길", UserTagVisibility.PRIVATE)))
                .thenReturn(new UserTagView(11L, "퇴근길", UserTagVisibility.PRIVATE));
        when(commandService.updateUserTag(new UpdateUserTagCommand(1L, 11L, "밤", null)))
                .thenThrow(new CustomException(ExceptionCode.USER_TAG_NAME_DUPLICATED));

        mockMvc.perform(patch("/api/user-tags/{userTagId}", 11L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"퇴근길\",\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.name").value("퇴근길"))
                .andExpect(jsonPath("$.response.visibility").value("PRIVATE"));

        mockMvc.perform(patch("/api/user-tags/{userTagId}", 11L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"밤\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_NAME_DUPLICATED"))
                .andExpect(jsonPath("$.response.status").value(409));
    }

    @Test
    void 태그_수정은_변경값이_없거나_공백이름이면_400이다() throws Exception {
        mockMvc.perform(patch("/api/user-tags/{userTagId}", 11L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/user-tags/{userTagId}", 11L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(commandService);
    }

    @Test
    void 메모_수정은_저장_카탈로그_메모를_반환하고_없는_ID는_404로_응답한다() throws Exception {
        when(commandService.updateMemo(1L, 100L, "수정")).thenReturn(new SavedCatalogView(100L, "수정"));
        when(commandService.updateMemo(1L, 999L, "수정"))
                .thenThrow(new CustomException(ExceptionCode.SAVED_CATALOG_NOT_FOUND));

        mockMvc.perform(patch("/api/saved-catalogs/{savedCatalogId}", 100L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memo\":\"수정\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.savedCatalogId").value(100))
                .andExpect(jsonPath("$.response.memo").value("수정"));

        mockMvc.perform(patch("/api/saved-catalogs/{savedCatalogId}", 999L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memo\":\"수정\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.exceptionCode").value("SAVED_CATALOG_NOT_FOUND"))
                .andExpect(jsonPath("$.response.status").value(404));
    }

    @Test
    void 태그에서_항목을_제거하고_타인_태그는_403으로_응답한다() throws Exception {
        doThrow(new CustomException(ExceptionCode.USER_TAG_ACCESS_DENIED))
                .when(commandService).removeItem(1L, 12L, 100L);

        mockMvc.perform(delete("/api/user-tags/{userTagId}/items/{savedCatalogId}", 11L, 100L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(commandService).removeItem(1L, 11L, 100L);

        mockMvc.perform(delete("/api/user-tags/{userTagId}/items/{savedCatalogId}", 12L, 100L)
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_ACCESS_DENIED"))
                .andExpect(jsonPath("$.response.status").value(403));
    }

    private void assertSaveBadRequest(Map<String, Object> body) throws Exception {
        mockMvc.perform(post("/api/user-tags/items")
                        .with(user(new PrincipalDetails(1L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(commandService);
    }

    private Map<String, Object> saveBody(String subjectType, String spotifyId, String memo,
                                         List<Long> userTagIds, List<Map<String, String>> newUserTags) {
        Map<String, Object> body = new HashMap<>();
        body.put("subjectType", subjectType);
        body.put("spotifyId", spotifyId);
        body.put("memo", memo);
        body.put("userTagIds", userTagIds);
        body.put("newUserTags", newUserTags);
        return body;
    }
}
