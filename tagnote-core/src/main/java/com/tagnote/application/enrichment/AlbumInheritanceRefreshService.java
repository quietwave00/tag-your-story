package com.tagnote.application.enrichment;

import com.tagnote.application.resolution.TagResolutionService;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.domain.enrichment.subject.SubjectType;
import com.tagnote.infrastructure.persistence.resolution.SubjectTagResolvedJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AlbumInheritanceRefreshService {
    private final TrackJpaRepository tracks;
    private final TagResolutionService resolver;

    private final AlbumJpaRepository albums;
    private final SubjectTagResolvedJpaRepository resolved;

    @Transactional
    public void initializeMissing(ImportedTrack track) {
        long trackId = track.getCatalogTrackId();
        long albumId = track.getAlbum().getAlbumId();
        if (resolved.existsBySubjectTypeAndSubjectId(SubjectType.TRACK, trackId)
                || !resolved.existsBySubjectTypeAndSubjectId(SubjectType.ALBUM, albumId)) return;
        albums.lockForTagResolution(albumId);
        if (!resolved.existsBySubjectTypeAndSubjectId(SubjectType.TRACK, trackId))
            resolver.resolvePersistedTrack(track);
    }

    public void refresh(long albumId, long selectedTrackId) {
        for (Long trackId : tracks.findIdsByAlbumId(albumId)) {
            if (trackId != selectedTrackId) resolver.resolve(SubjectRef.track(trackId));
        }
    }
}
