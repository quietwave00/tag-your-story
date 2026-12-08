package com.tagnote.application.catalog.selection;

import com.tagnote.application.catalog.detail.CatalogDetailService;
import com.tagnote.application.catalog.detail.model.SpotifyArtistDetail;
import com.tagnote.application.catalog.importer.CatalogArtistWriteService;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateException;
import com.tagnote.application.catalog.importer.exception.CatalogDuplicateTarget;
import com.tagnote.core.exception.CustomException;
import com.tagnote.domain.catalog.CatalogImageUrl;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/*
 * Artist를 컬렉션에 저장하기 위한 최소 import(COLLECTION-005). 시스템 태그 수집과 태그 preview는 하지 않는다.
 * Spotify 조회는 트랜잭션 밖에서 하고, 쓰기는 CatalogArtistWriteService의 짧은 트랜잭션에서 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArtistSelectionService {

    private final ArtistJpaRepository artists;
    private final CatalogDetailService catalogDetails;
    private final CatalogArtistWriteService writer;

    /*
     * Catalog Artist PK를 반환한다.
     * - 이미지가 있는 기존 Artist: Spotify 호출 없음.
     * - 이미지가 없는 기존 Artist(Track/Album credit으로 생긴 것): Spotify 1회 조회로 비어 있을 때만 채운다.
     *   이 조회가 실패하면 이미지 없이 기존 Artist를 그대로 쓴다(이미지는 부가 정보).
     * - 없는 Artist: Spotify 1회 조회 후 이름·이미지로 생성한다. 조회 실패는 DB 변경 없이 전파한다.
     */
    public long select(String spotifyArtistId) {
        Optional<ArtistEntity> existing = artists.findBySpotifyId(spotifyArtistId);
        if (existing.isPresent()) {
            return fillMissingImage(existing.get());
        }
        SpotifyArtistDetail detail = catalogDetails.getArtist(spotifyArtistId);
        try {
            return writer.create(spotifyArtistId, detail.name(), detail.imageUrl());
        } catch (CatalogDuplicateException conflict) {
            if (conflict.getTarget() != CatalogDuplicateTarget.ARTIST) {
                throw conflict;
            }
            // 동시 최초 저장 또는 Track/Album import와 경합했다. canonical row를 다시 읽는다(ADR-009).
            ArtistEntity concurrent = artists.findBySpotifyId(spotifyArtistId).orElseThrow(() -> conflict);
            fillImage(concurrent, detail);
            return concurrent.getArtistId();
        }
    }

    private long fillMissingImage(ArtistEntity artist) {
        if (artist.hasImage()) {
            return artist.getArtistId();
        }
        SpotifyArtistDetail detail;
        try {
            detail = catalogDetails.getArtist(artist.getSpotifyId());
        } catch (CustomException failure) {
            log.warn("Artist image lookup failed; saving without image. spotifyArtistId={}, code={}",
                    artist.getSpotifyId(), failure.getExceptionCode());
            return artist.getArtistId();
        }
        fillImage(artist, detail);
        return artist.getArtistId();
    }

    private void fillImage(ArtistEntity artist, SpotifyArtistDetail detail) {
        if (!artist.hasImage() && CatalogImageUrl.normalize(detail.imageUrl()) != null) {
            writer.fillImageUrlIfMissing(artist.getArtistId(), detail.imageUrl());
        }
    }
}
