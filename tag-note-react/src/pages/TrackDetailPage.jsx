import SaveToTagsButton from '../features/userTagCollections/SaveToTagsButton.jsx';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import BackButton from '../components/common/BackButton.jsx';
import SubjectGenreTags from '../features/genreGraph/SubjectGenreTags.jsx';
import useDetailScrollTop from '../hooks/useDetailScrollTop.js';
import useArtworkAmbient from '../hooks/useArtworkAmbient.js';
import useSubjectTags from '../hooks/useSubjectTags.js';
import { catalogSubjectTagsService } from '../services/catalogSubjectTagsService.js';
import { trackService } from '../services/trackService.js';
import { buildRoute, routes } from '../utils/routes.js';
import { toSlug } from '../utils/slug.js';
import { getTrackSearch } from '../utils/trackSearchStorage.js';
import { createDetailNavigationState, getDetailBackTarget } from '../utils/detailNavigation.js';
import '../styles/trackDetail.css';

const DEFAULT_PAGE = 1;

function confirmedGenres(tags, origin) {
  if (tags?.tagDisplayStatus !== 'CONFIRMED') return [];
  return tags.systemTags.filter((tag) => ['GENRE', 'STYLE', 'UNCLASSIFIED'].includes(tag.tagType) && tag.origin === origin);
}

function selectTrackTags(track, album) {
  const direct = confirmedGenres(track.tags, 'TRACK');
  if (direct.length) return { tags: { tagDisplayStatus: 'CONFIRMED', systemTags: direct } };

  const stored = confirmedGenres(album.tags, 'ALBUM');
  const inherited = stored.length ? stored : confirmedGenres(track.tags, 'ALBUM');
  if (inherited.length) {
    return { albumBased: true, tags: { tagDisplayStatus: 'CONFIRMED', systemTags: inherited } };
  }
  return track;
}

export default function TrackDetailPage() {
  const { t } = useTranslation(['tracks', 'common']);
  const { trackId, slug } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const [track, setTrack] = useState(null);
  const [isTrackLoading, setIsTrackLoading] = useState(true);
  const [trackError, setTrackError] = useState(null);
  const trackTags = useSubjectTags('TRACK', trackId, catalogSubjectTagsService.importTrack);
  const albumId = track?.trackId === trackId ? track?.spotifyAlbumId : null;
  const albumTags = useSubjectTags('ALBUM', albumId, catalogSubjectTagsService.readStored);
  const subjectTags = selectTrackTags(trackTags, albumTags);

  useDetailScrollTop(trackId);
  useArtworkAmbient(track?.trackId === trackId ? track.imageUrl : null);

  useEffect(() => {
    if (!trackId) {
      return;
    }

    let ignore = false;

    async function loadTrackDetail() {
      setIsTrackLoading(true);

      try {
        const response = await trackService.getDetailTrackById(trackId);

        if (!ignore) {
          setTrack(response);
          setTrackError(null);
        }
      } catch (error) {
        if (!ignore) {
          setTrack(null);
          setTrackError(error);
        }
      } finally {
        if (!ignore) {
          setIsTrackLoading(false);
        }
      }
    }

    loadTrackDetail();

    return () => {
      ignore = true;
    };
  }, [trackId]);

  useEffect(() => {
    if (track?.trackId === trackId && slug !== toSlug(track.title)) {
      navigate(buildRoute.trackDetail(trackId, track.title), { replace: true, state: location.state });
    }
  }, [location.state, navigate, slug, track, trackId]);

  const handleBack = () => {
    const target = getDetailBackTarget(location);
    if (target) {
      navigate(target.path, { state: target.state });
      return;
    }
    const { keyword, page } = getTrackSearch();

    if (keyword) {
      navigate(`${routes.tracks}?keyword=${encodeURIComponent(keyword)}&page=${page || DEFAULT_PAGE}`);
      return;
    }

    navigate(routes.tracks);
  };

  return (
    <div className="track-detail-page detail-page-frame">
      <BackButton onClick={handleBack} />

      <section className="track-detail-card" aria-labelledby="track-detail-title">
        {isTrackLoading ? (
          <>
            <span className="visually-hidden" role="status">{t('detail.loading')}</span>
            <span aria-hidden="true" className="track-detail-image skeleton-block" />
            <div aria-hidden="true" className="track-detail-content track-detail-skeleton">
              <span className="skeleton-block" />
              <span className="skeleton-block" />
              <span className="skeleton-block" />
              <span className="skeleton-block" />
            </div>
          </>
        ) : null}
        {!isTrackLoading && trackError ? (
          <p className="track-detail-message error">{t('detail.error')}</p>
        ) : null}
        {!isTrackLoading && !trackError && track ? (
          <>
            <img
              className="track-detail-image"
              src={track.imageUrl}
              alt={t('common:images.albumCover', { title: track.title })}
            />
            <div className="track-detail-content">
              <SubjectGenreTags key={trackId} {...subjectTags} hero />
              <h1 className="track-detail-title" id="track-detail-title">
                {track.title}
              </h1>
              <dl className="track-detail-meta">
                <div className="track-detail-meta-row">
                  <dt>{t('metadata.artist')}</dt>
                  <dd>{track.spotifyArtistId ? (
                    <Link className="track-detail-meta-link" state={createDetailNavigationState(location)} to={buildRoute.artistDetail(track.spotifyArtistId, track.artistName)}>{track.artistName}</Link>
                  ) : track.artistName}</dd>
                </div>
                <div className="track-detail-meta-row">
                  <dt>{t('metadata.album')}</dt>
                  <dd>{track.spotifyAlbumId ? (
                    <Link className="track-detail-meta-link" state={createDetailNavigationState(location)} to={buildRoute.albumDetail(track.spotifyAlbumId, track.albumName)}>{track.albumName}</Link>
                  ) : track.albumName}</dd>
                </div>
              </dl>
              <SaveToTagsButton key={trackId} subjectType="TRACK" spotifyId={trackId} />
            </div>
          </>
        ) : null}
      </section>
    </div>
  );
}
