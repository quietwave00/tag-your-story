package com.tagnote.api.domain.comment;

import com.tagnote.api.auth.PrincipalDetails;
import com.tagnote.api.support.WebMvcMethodSecurityTestConfig;
import com.tagnote.application.comment.UserTagCommentCommandService;
import com.tagnote.application.comment.UserTagCommentQueryService;
import com.tagnote.application.comment.model.UserTagCommentPage;
import com.tagnote.application.comment.model.UserTagCommentThread;
import com.tagnote.application.comment.model.UserTagCommentView;
import com.tagnote.application.comment.model.UserTagReplyPage;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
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

@WebMvcTest(UserTagCommentController.class)
@Import(WebMvcMethodSecurityTestConfig.class)
class UserTagCommentControllerTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 4, 10, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserTagCommentCommandService commandService;

    @MockBean
    private UserTagCommentQueryService queryService;

    @Test
    void 비로그인도_최상위_댓글과_대댓글_수를_조회하고_mine은_false다() throws Exception {
        when(queryService.getComments(11L, null, 1)).thenReturn(new UserTagCommentPage(List.of(
                new UserTagCommentThread(view(100L, null, false), 2L)
        ), 21L));

        mockMvc.perform(get("/api/user-tags/11/comments").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.totalCount").value(21))
                .andExpect(jsonPath("$.response.comments[0].comment.commentId").value(100))
                .andExpect(jsonPath("$.response.comments[0].comment.parentId").isEmpty())
                .andExpect(jsonPath("$.response.comments[0].comment.nickname").value("탈퇴한 사용자"))
                .andExpect(jsonPath("$.response.comments[0].comment.mine").value(false))
                .andExpect(jsonPath("$.response.comments[0].replyCount").value(2));
    }

    @Test
    void 로그인_조회는_viewerId를_전달한다() throws Exception {
        when(queryService.getReplies(11L, 100L, 7L, 0)).thenReturn(new UserTagReplyPage(List.of(
                view(101L, 100L, true)
        ), 1L));

        mockMvc.perform(get("/api/user-tags/11/comments/100/replies")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.replies[0].parentId").value(100))
                .andExpect(jsonPath("$.response.replies[0].mine").value(true))
                .andExpect(jsonPath("$.response.totalCount").value(1));
        verify(queryService).getReplies(11L, 100L, 7L, 0);
    }

    @Test
    void 댓글_수를_count로_반환한다() throws Exception {
        when(queryService.countComments(11L)).thenReturn(5L);

        mockMvc.perform(get("/api/user-tags/11/comments/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.count").value(5));
    }

    @Test
    void 음수_page는_400이고_서비스를_호출하지_않는다() throws Exception {
        mockMvc.perform(get("/api/user-tags/11/comments").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/user-tags/11/comments/100/replies").param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(queryService);
    }

    @Test
    void PRIVATE이나_없는_태그의_댓글_조회는_USER_TAG_NOT_FOUND다() throws Exception {
        when(queryService.getComments(anyLong(), any(), anyInt()))
                .thenThrow(new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));

        mockMvc.perform(get("/api/user-tags/99/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_NOT_FOUND"))
                .andExpect(jsonPath("$.response.status").value(404));
    }

    @Test
    void 댓글_작성은_본문과_부모_id를_전달한다() throws Exception {
        when(commandService.create(7L, 11L, "좋아요", 100L)).thenReturn(view(101L, 100L, true));

        mockMvc.perform(post("/api/user-tags/11/comments")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"좋아요\",\"parentId\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.commentId").value(101))
                .andExpect(jsonPath("$.response.mine").value(true));
        verify(commandService).create(7L, 11L, "좋아요", 100L);
    }

    @Test
    void 댓글_쓰기는_인증이_없으면_차단된다() throws Exception {
        mockMvc.perform(post("/api/user-tags/11/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"좋아요\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/user-tag-comments/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"수정\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/user-tag-comments/100"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(commandService);
    }

    @Test
    void 공백이나_255자_초과_본문은_400이다() throws Exception {
        mockMvc.perform(post("/api/user-tags/11/comments")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/user-tag-comments/100")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + "a".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(commandService);
    }

    @Test
    void 작성자가_아니면_수정과_삭제는_COMMENT_ACCESS_DENIED_403이다() throws Exception {
        when(commandService.edit(7L, 100L, "수정")).thenThrow(new CustomException(ExceptionCode.COMMENT_ACCESS_DENIED));
        doThrow(new CustomException(ExceptionCode.COMMENT_ACCESS_DENIED)).when(commandService).remove(7L, 100L);

        mockMvc.perform(patch("/api/user-tag-comments/100")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"수정\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("COMMENT_ACCESS_DENIED"))
                .andExpect(jsonPath("$.response.status").value(403));
        mockMvc.perform(delete("/api/user-tag-comments/100")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.exceptionCode").value("COMMENT_ACCESS_DENIED"))
                .andExpect(jsonPath("$.response.status").value(403));
    }

    @Test
    void 작성자는_댓글을_수정하고_삭제한다() throws Exception {
        when(commandService.edit(7L, 100L, "수정")).thenReturn(view(100L, null, true));

        mockMvc.perform(patch("/api/user-tag-comments/100")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"수정\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.commentId").value(100));
        mockMvc.perform(delete("/api/user-tag-comments/100")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(commandService).remove(7L, 100L);
    }

    private UserTagCommentView view(long commentId, Long parentId, boolean mine) {
        return new UserTagCommentView(commentId, parentId, mine ? "me" : "탈퇴한 사용자", "본문", AT, AT, mine);
    }
}
