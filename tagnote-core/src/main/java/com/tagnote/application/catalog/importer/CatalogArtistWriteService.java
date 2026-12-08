package com.tagnote.application.catalog.importer;

import com.tagnote.application.catalog.importer.port.CatalogConflictTranslator;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Artist 최소 import의 짧은 쓰기 트랜잭션(COLLECTION-005). 외부 호출은 하지 않는다.
 * 생성 경합은 uk_artist_spotify_id 위반을 CatalogDuplicateException으로 바꿔 호출자가 재조회하게 한다(ADR-009).
 */
@Service
@RequiredArgsConstructor
public class CatalogArtistWriteService {

    private final ArtistJpaRepository artists;
    private final CatalogConflictTranslator conflictTranslator;

    @Transactional
    public long create(String spotifyArtistId, String name, String imageUrl) {
        try {
            return artists.saveAndFlush(ArtistEntity.create(name, spotifyArtistId, imageUrl)).getArtistId();
        } catch (DataIntegrityViolationException failure) {
            throw conflictTranslator.translate(failure);
        }
    }

    /*
     * 이미지가 비어 있을 때만 채운다. 그 사이 다른 요청이 채웠다면 덮어쓰지 않는다.
     */
    @Transactional
    public void fillImageUrlIfMissing(long artistId, String imageUrl) {
        artists.findById(artistId).ifPresent(artist -> artist.fillImageUrlIfMissing(imageUrl));
    }
}
