package com.tagnote.api.domain.usertag;

import com.tagnote.api.auth.PrincipalDetails;
import com.tagnote.api.support.WebMvcMethodSecurityTestConfig;
import com.tagnote.application.usertag.CollectionQueryService;
import com.tagnote.application.usertag.model.CollectionCard;
import com.tagnote.application.usertag.model.CollectionCardPage;
import com.tagnote.application.usertag.model.CollectionDetail;
import com.tagnote.application.usertag.model.CollectionItem;
import com.tagnote.application.usertag.model.CollectionItemPage;
import com.tagnote.application.usertag.model.CollectionOrderType;
import com.tagnote.application.usertag.model.CollectionPreviewItem;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagVisibility;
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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CollectionController.class)
@Import(WebMvcMethodSecurityTestConfig.class)
class CollectionControllerTest {

    private static final LocalDateTime SAVED_AT = LocalDateTime.of(2026, 12, 4, 10, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CollectionQueryService queryService;

    @Test
    void 비로그인도_Track이_저장된_공개_컬렉션_카드와_totalCount를_조회한다() throws Exception {
        when(queryService.getCollections(SavedCatalogSubjectType.TRACK, "spotify-track", CollectionOrderType.SAVED_AT, 1))
                .thenReturn(new CollectionCardPage(List.of(new CollectionCard(11L, "출근길", "탈퇴한 사용자", 3L, 5L,
                        "메모", SAVED_AT, List.of(new CollectionPreviewItem(SavedCatalogSubjectType.ALBUM,
                                "spotify-album", "Album", null)))), 9L));

        mockMvc.perform(get("/api/catalog/tracks/spotify-track/collections").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.totalCount").value(9))
                .andExpect(jsonPath("$.response.collections[0].userTagId").value(11))
                .andExpect(jsonPath("$.response.collections[0].ownerNickname").value("탈퇴한 사용자"))
                .andExpect(jsonPath("$.response.collections[0].itemCount").value(3))
                .andExpect(jsonPath("$.response.collections[0].likeCount").value(5))
                .andExpect(jsonPath("$.response.collections[0].memo").value("메모"))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].subjectType").value("ALBUM"))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].imageUrl").isEmpty());
    }

    @Test
    void Album_목록은_page를_생략하면_0페이지를_조회한다() throws Exception {
        when(queryService.getCollections(SavedCatalogSubjectType.ALBUM, "spotify-album", CollectionOrderType.SAVED_AT, 0))
                .thenReturn(new CollectionCardPage(List.of(), 0L));

        mockMvc.perform(get("/api/catalog/albums/spotify-album/collections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.collections").isEmpty())
                .andExpect(jsonPath("$.response.totalCount").value(0));
    }

    @Test
    void order_type_LIKE를_서비스에_전달하고_잘못된_값은_400이다() throws Exception {
        when(queryService.getCollections(SavedCatalogSubjectType.TRACK, "spotify-track", CollectionOrderType.LIKE, 0))
                .thenReturn(new CollectionCardPage(List.of(), 0L));

        mockMvc.perform(get("/api/catalog/tracks/spotify-track/collections").param("order-type", "LIKE"))
                .andExpect(status().isOk());
        verify(queryService).getCollections(SavedCatalogSubjectType.TRACK, "spotify-track", CollectionOrderType.LIKE, 0);

        mockMvc.perform(get("/api/catalog/albums/spotify-album/collections").param("order-type", "POPULAR"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 공개_컬렉션_수를_count로_반환한다() throws Exception {
        when(queryService.countCollections(SavedCatalogSubjectType.TRACK, "spotify-track")).thenReturn(4L);
        when(queryService.countCollections(SavedCatalogSubjectType.ALBUM, "spotify-album")).thenReturn(2L);

        mockMvc.perform(get("/api/catalog/tracks/spotify-track/collections/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.count").value(4));
        mockMvc.perform(get("/api/catalog/albums/spotify-album/collections/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.count").value(2));
    }

    @Test
    void 비로그인도_Artist가_저장된_공개_컬렉션_카드를_조회하고_Artist_미리보기를_받는다() throws Exception {
        when(queryService.getCollections(SavedCatalogSubjectType.ARTIST, "spotify-artist", CollectionOrderType.LIKE, 1))
                .thenReturn(new CollectionCardPage(List.of(new CollectionCard(12L, "최애", "owner", 1L, 0L,
                        "아티스트 메모", SAVED_AT, List.of(new CollectionPreviewItem(SavedCatalogSubjectType.ARTIST,
                                "spotify-artist", "Artist", "https://img/artist")))), 1L));

        mockMvc.perform(get("/api/catalog/artists/spotify-artist/collections")
                        .param("order-type", "LIKE").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.totalCount").value(1))
                .andExpect(jsonPath("$.response.collections[0].userTagId").value(12))
                .andExpect(jsonPath("$.response.collections[0].memo").value("아티스트 메모"))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].subjectType").value("ARTIST"))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].title").value("Artist"))
                .andExpect(jsonPath("$.response.collections[0].previewItems[0].imageUrl")
                        .value("https://img/artist"));
    }

    @Test
    void Artist_공개_컬렉션_수를_count로_반환한다() throws Exception {
        when(queryService.countCollections(SavedCatalogSubjectType.ARTIST, "spotify-artist")).thenReturn(3L);

        mockMvc.perform(get("/api/catalog/artists/spotify-artist/collections/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.count").value(3));
    }

    @Test
    void 상세의_Artist_항목은_subjectType_ARTIST와_빈_artistNames로_응답한다() throws Exception {
        CollectionDetail tag = new CollectionDetail(11L, "최애", UserTagVisibility.PUBLIC, "owner", 1L, 0L, false);
        CollectionItem artist = new CollectionItem(101L, SavedCatalogSubjectType.ARTIST, "spotify-artist",
                "Artist", List.of(), "https://img/artist", null, SAVED_AT);
        when(queryService.getCollection(11L, null, 0)).thenReturn(new CollectionItemPage(tag, List.of(artist), 1L));

        mockMvc.perform(get("/api/user-tags/11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.items[0].subjectType").value("ARTIST"))
                .andExpect(jsonPath("$.response.items[0].title").value("Artist"))
                .andExpect(jsonPath("$.response.items[0].artistNames").isEmpty())
                .andExpect(jsonPath("$.response.items[0].imageUrl").value("https://img/artist"));
    }

    @Test
    void 음수_page는_400이고_서비스를_호출하지_않는다() throws Exception {
        mockMvc.perform(get("/api/catalog/tracks/spotify-track/collections").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/catalog/albums/spotify-album/collections").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/catalog/artists/spotify-artist/collections").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/user-tags/11").param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(queryService);
    }

    @Test
    void 비로그인_상세_조회는_viewerId_null로_호출한다() throws Exception {
        when(queryService.getCollection(11L, null, 0)).thenReturn(detail(false));

        mockMvc.perform(get("/api/user-tags/11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response.tag.userTagId").value(11))
                .andExpect(jsonPath("$.response.tag.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.response.tag.liked").doesNotExist())
                .andExpect(jsonPath("$.response.tag.mine").value(false))
                .andExpect(jsonPath("$.response.items[0].savedCatalogId").value(100))
                .andExpect(jsonPath("$.response.items[0].artistNames[0]").value("A"))
                .andExpect(jsonPath("$.response.items[0].imageUrl").value("https://img/cover"))
                .andExpect(jsonPath("$.response.totalCount").value(1));
        verify(queryService).getCollection(11L, null, 0);
    }

    @Test
    void 로그인_상세_조회는_viewerId를_전달한다() throws Exception {
        CollectionItemPage page = detail(true);
        when(queryService.getCollection(11L, 7L, 2)).thenReturn(page);

        mockMvc.perform(get("/api/user-tags/11").param("page", "2")
                        .with(user(new PrincipalDetails(7L, Role.ROLE_USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.tag.mine").value(true))
                .andExpect(jsonPath("$.response.tag.likeCount").value(4));
        verify(queryService).getCollection(11L, 7L, 2);
    }

    @Test
    void 없거나_볼_수_없는_컬렉션은_success_false와_USER_TAG_NOT_FOUND다() throws Exception {
        when(queryService.getCollection(anyLong(), isNull(), anyInt()))
                .thenThrow(new CustomException(ExceptionCode.USER_TAG_NOT_FOUND));

        mockMvc.perform(get("/api/user-tags/99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.response.exceptionCode").value("USER_TAG_NOT_FOUND"))
                .andExpect(jsonPath("$.response.status").value(404));
    }

    private CollectionItemPage detail(boolean mine) {
        return new CollectionItemPage(
                new CollectionDetail(11L, "출근길", UserTagVisibility.PUBLIC, "owner", 1L, 4L, mine),
                List.of(new CollectionItem(100L, SavedCatalogSubjectType.TRACK, "spotify-track", "Track",
                        List.of("A", "B"), "https://img/cover", "메모", SAVED_AT)),
                1L
        );
    }
}
