package com.tagnote.application.usertag;

import com.tagnote.application.catalog.detail.model.AlbumDetail;
import com.tagnote.application.catalog.detail.model.TrackDetail;
import com.tagnote.application.catalog.selection.AlbumSelectionService;
import com.tagnote.application.catalog.selection.ArtistSelectionService;
import com.tagnote.application.catalog.selection.TrackSelectionService;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.application.usertag.model.SavedCatalogSubject;
import com.tagnote.application.usertag.model.SavedCatalogView;
import com.tagnote.application.usertag.model.UpdateUserTagCommand;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import com.tagnote.application.usertag.model.UserTagView;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/*
 * 컬렉션 쓰기 유스케이스. Catalog selection(Spotify import·enrichment, Artist는 최소 import)은 트랜잭션 밖에서 먼저 수행하고,
 * 확보한 Catalog PK로 쓰기 트랜잭션을 시작한다.
 */
@Service
@RequiredArgsConstructor
public class UserTagItemCommandService {

    private final TrackSelectionService trackSelectionService;
    private final AlbumSelectionService albumSelectionService;
    private final ArtistSelectionService artistSelectionService;
    private final UserTagItemTransactionalWriter writer;

    public UserTagItemSaveResult save(SaveUserTagItemCommand command) {
        SavedCatalogSubject subject = selectSubject(command.subjectType(), command.spotifyId());
        return writer.save(command, subject);
    }

    public UserTagView updateUserTag(UpdateUserTagCommand command) {
        return writer.updateUserTag(command);
    }

    public SavedCatalogView updateMemo(Long userId, Long savedCatalogId, String memo) {
        return writer.updateMemo(userId, savedCatalogId, memo);
    }

    public void removeItem(Long userId, Long userTagId, Long savedCatalogId) {
        writer.removeItem(userId, userTagId, savedCatalogId);
    }

    private SavedCatalogSubject selectSubject(SavedCatalogSubjectType type, String spotifyId) {
        return switch (type) {
            case TRACK -> {
                TrackDetail detail = trackSelectionService.select(spotifyId);
                yield new SavedCatalogSubject(type, detail.track().getCatalogTrackId());
            }
            case ALBUM -> {
                AlbumDetail detail = albumSelectionService.select(spotifyId);
                yield new SavedCatalogSubject(type, detail.album().getAlbumId());
            }
            // Artist는 시스템 태그 수집 없이 최소 import만 한다(COLLECTION-005).
            case ARTIST -> new SavedCatalogSubject(type, artistSelectionService.select(spotifyId));
        };
    }
}
