package com.tagnote.domain.usertag;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserTagItemEntityTest {

    @Test
    void 태그_소유자와_저장_카탈로그_소유자가_같으면_연결한다() {
        UserEntity owner = UserEntity.builder().userId(1L).build();
        UserTagEntity tag = UserTagEntity.create(owner, "출근길");
        SavedCatalogEntity saved = SavedCatalogEntity.forTrack(owner, track(), null);

        UserTagItemEntity item = UserTagItemEntity.of(tag, saved);

        assertThat(item.getUserTag()).isSameAs(tag);
        assertThat(item.getSavedCatalog()).isSameAs(saved);
    }

    @Test
    void 태그_소유자와_저장_카탈로그_소유자가_다르면_거부한다() {
        UserTagEntity tag = UserTagEntity.create(UserEntity.builder().userId(1L).build(), "출근길");
        SavedCatalogEntity saved = SavedCatalogEntity.forTrack(UserEntity.builder().userId(2L).build(), track(), null);

        assertThatThrownBy(() -> UserTagItemEntity.of(tag, saved))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private TrackEntity track() {
        TrackEntity track = mock(TrackEntity.class);
        when(track.getTrackId()).thenReturn(10L);
        return track;
    }
}
