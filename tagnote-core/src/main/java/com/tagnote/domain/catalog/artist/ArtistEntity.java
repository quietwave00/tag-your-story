package com.tagnote.domain.catalog.artist;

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
        name = "artist",
        uniqueConstraints = @UniqueConstraint(name = "uk_artist_spotify_id", columnNames = "spotify_id"),
        indexes = {
                @Index(name = "idx_artist_musicbrainz_id", columnList = "musicbrainz_id"),
                @Index(name = "idx_artist_name", columnList = "name")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArtistEntity extends BaseTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long artistId;

    @Column(nullable = false)
    private String name;

    @Column(name = "spotify_id", nullable = false)
    private String spotifyId;

    @Column(name = "musicbrainz_id")
    private String musicbrainzId;

    /*
     * 아티스트 대표 이미지 URL(COLLECTION-005). Track/Album credit으로 생긴 Artist는 null이고,
     * Artist를 컬렉션에 저장할 때 Spotify Artist 조회로 채운다. 이미지가 없으면 null이다.
     */
    @Column(name = "image_url", length = CatalogImageUrl.MAX_LENGTH)
    private String imageUrl;

    private ArtistEntity(String name, String spotifyId, String imageUrl) {
        this.name = name;
        this.spotifyId = spotifyId;
        this.imageUrl = CatalogImageUrl.normalize(imageUrl);
    }

    public static ArtistEntity create(String name, String spotifyId) {
        return create(name, spotifyId, null);
    }

    public static ArtistEntity create(String name, String spotifyId, String imageUrl) {
        return new ArtistEntity(name, spotifyId, imageUrl);
    }

    public boolean hasImage() {
        return imageUrl != null;
    }

    /*
     * 이미지가 비어 있을 때만 채운다. 이미 저장된 값은 덮어쓰지 않는다.
     */
    public void fillImageUrlIfMissing(String imageUrl) {
        if (this.imageUrl == null) {
            this.imageUrl = CatalogImageUrl.normalize(imageUrl);
        }
    }
}
