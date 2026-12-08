package com.tagnote.core.domain.usertag;

import com.tagnote.core.domain.BaseTime;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;

import java.util.Objects;

/*
 * 사용자가 컬렉션(UserTag)에 저장한 카탈로그와 그 메모. 사용자당 카탈로그 1건이다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "saved_catalog",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_saved_catalog_owner_subject",
                columnNames = {"user_id", "subject_type", "subject_id"}
        ),
        indexes = @Index(name = "idx_saved_catalog_subject", columnList = "subject_type,subject_id")
)
@Check(name = "ck_saved_catalog_subject", constraints =
        "(subject_type = 'TRACK' and track_id is not null and album_id is null and artist_id is null"
                + " and subject_id = track_id)"
                + " or (subject_type = 'ALBUM' and album_id is not null and track_id is null and artist_id is null"
                + " and subject_id = album_id)"
                + " or (subject_type = 'ARTIST' and artist_id is not null and track_id is null and album_id is null"
                + " and subject_id = artist_id)")
public class SavedCatalogEntity extends BaseTime {

    public static final int MAX_MEMO_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long savedCatalogId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity owner;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 10)
    private SavedCatalogSubjectType subjectType;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "track_id")
    private TrackEntity track;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "album_id")
    private AlbumEntity album;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "artist_id")
    private ArtistEntity artist;

    @Column(length = MAX_MEMO_LENGTH)
    private String memo;

    private SavedCatalogEntity(UserEntity owner, SavedCatalogSubjectType subjectType, Long subjectId,
                               TrackEntity track, AlbumEntity album, ArtistEntity artist, String memo) {
        this.owner = Objects.requireNonNull(owner, "Saved catalog owner must not be null");
        this.subjectType = subjectType;
        this.subjectId = subjectId;
        this.track = track;
        this.album = album;
        this.artist = artist;
        this.memo = normalizeMemo(memo);
    }

    /*
     * 비즈니스 로직
     */
    public static SavedCatalogEntity forTrack(UserEntity owner, TrackEntity track, String memo) {
        Objects.requireNonNull(track, "Saved catalog track must not be null");
        Long trackId = Objects.requireNonNull(track.getTrackId(), "Saved catalog track id must not be null");
        return new SavedCatalogEntity(owner, SavedCatalogSubjectType.TRACK, trackId, track, null, null, memo);
    }

    public static SavedCatalogEntity forAlbum(UserEntity owner, AlbumEntity album, String memo) {
        Objects.requireNonNull(album, "Saved catalog album must not be null");
        Long albumId = Objects.requireNonNull(album.getAlbumId(), "Saved catalog album id must not be null");
        return new SavedCatalogEntity(owner, SavedCatalogSubjectType.ALBUM, albumId, null, album, null, memo);
    }

    public static SavedCatalogEntity forArtist(UserEntity owner, ArtistEntity artist, String memo) {
        Objects.requireNonNull(artist, "Saved catalog artist must not be null");
        Long artistId = Objects.requireNonNull(artist.getArtistId(), "Saved catalog artist id must not be null");
        return new SavedCatalogEntity(owner, SavedCatalogSubjectType.ARTIST, artistId, null, null, artist, memo);
    }

    public void changeMemo(String memo) {
        this.memo = normalizeMemo(memo);
    }

    public boolean isOwnedBy(Long userId) {
        return Objects.equals(owner.getUserId(), userId);
    }

    /*
     * 빈 문자열은 메모 없음(null)으로 저장하고, 그 외 입력은 변형하지 않는다.
     */
    private static String normalizeMemo(String memo) {
        if (memo == null || memo.isEmpty()) {
            return null;
        }
        if (memo.length() > MAX_MEMO_LENGTH) {
            throw new IllegalArgumentException("Saved catalog memo must be at most " + MAX_MEMO_LENGTH + " characters");
        }
        return memo;
    }
}
