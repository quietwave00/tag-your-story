package com.tagnote.domain.catalog.album;

import com.tagnote.core.domain.BaseTime;
import com.tagnote.domain.catalog.CatalogImageUrl;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
        name = "album",
        uniqueConstraints = @UniqueConstraint(name = "uk_album_spotify_id", columnNames = "spotify_id"),
        indexes = {
                @Index(name = "idx_album_title", columnList = "title")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AlbumEntity extends BaseTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long albumId;

    @Column(nullable = false)
    private String title;

    @Column(name = "spotify_id", nullable = false)
    private String spotifyId;

    public static final int MAX_IMAGE_URL_LENGTH = CatalogImageUrl.MAX_LENGTH;

    @Column(name = "release_year")
    private Integer releaseYear;

    /*
     * 커버 이미지 URL. Spotify에 이미지가 없으면 null이다. Track 커버도 소속 Album의 이 값을 쓴다.
     */
    @Column(name = "image_url", length = MAX_IMAGE_URL_LENGTH)
    private String imageUrl;

    private AlbumEntity(String title, String spotifyId, Integer releaseYear, String imageUrl) {
        this.title = title;
        this.spotifyId = spotifyId;
        this.releaseYear = releaseYear;
        this.imageUrl = CatalogImageUrl.normalize(imageUrl);
    }

    public static AlbumEntity create(String title, String spotifyId, Integer releaseYear) {
        return create(title, spotifyId, releaseYear, null);
    }

    public static AlbumEntity create(String title, String spotifyId, Integer releaseYear, String imageUrl) {
        return new AlbumEntity(title, spotifyId, releaseYear, imageUrl);
    }

    /*
     * 커버 이미지가 비어 있을 때만 채운다. 이미 저장된 값은 덮어쓰지 않는다.
     */
    public void fillImageUrlIfMissing(String imageUrl) {
        if (this.imageUrl == null) {
            this.imageUrl = CatalogImageUrl.normalize(imageUrl);
        }
    }
}
