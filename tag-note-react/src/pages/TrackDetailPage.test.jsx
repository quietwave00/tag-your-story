import { userTagCollectionService } from '../services/userTagCollectionService.js';
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Link, MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import i18n from '../i18n/index.js';
import { trackService } from '../services/trackService.js';
import { catalogSubjectTagsService } from '../services/catalogSubjectTagsService.js';
import * as genreGraphService from '../services/genreGraphService.js';
import { clearGenreGraphCache } from '../features/genreGraph/graphCache.js';
import { LAYOUT_VERSION } from '../features/genreGraph/layoutSnapshot.js';

import { authStore } from '../store/authStore.js';
import TrackDetailPage from './TrackDetailPage.jsx';
import { getDetailBackTarget } from '../utils/detailNavigation.js';

vi.mock('../features/genreGraph/GenreCanvas.jsx', () => ({ default: () => <div data-testid="preview-canvas" /> }));

function CurrentPath() {
  const location = useLocation();
  return <><p>Path: {location.pathname}</p><p>Return: {getDetailBackTarget(location)?.path}</p></>;
}

function renderTrack(path = '/track/track-1/track-title') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <CurrentPath />
      <Link to="/track/track-2/next">Next track</Link>
      <Routes>
        <Route path="/track/:trackId" element={<TrackDetailPage />} />
        <Route path="/track/:trackId/:slug" element={<TrackDetailPage />} />
        <Route path="/artist/:spotifyArtistId/:slug" element={<p>Artist destination</p>} />
        <Route path="/album/:spotifyAlbumId/:slug" element={<p>Album destination</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(async () => {
  clearGenreGraphCache();
  vi.spyOn(genreGraphService, 'loadGenreGraph').mockResolvedValue({ schemaVersion: 1, graphVersion: 'v1', completeness: 'COMPLETE', nodes: [{ id: 'musicbrainz:genre:test', name: 'Graph genre' }], edges: [], layout: { graphVersion: 'v1', layoutVersion: LAYOUT_VERSION, positions: [{ id: 'musicbrainz:genre:test', x: 0, y: 0 }] } });
  localStorage.clear();
  authStore.clear();
  await i18n.changeLanguage('en');
  vi.spyOn(trackService, 'getDetailTrackById').mockResolvedValue({ trackId: 'track-1', title: 'Track title', artistName: 'Artist', albumName: 'Album', spotifyArtistId: 'artist-1', spotifyAlbumId: 'album-1' });
  vi.spyOn(catalogSubjectTagsService, 'readStored').mockResolvedValue({ systemTags: [], tagDisplayStatus: 'EMPTY' });
  vi.spyOn(catalogSubjectTagsService, 'importTrack').mockResolvedValue({ systemTags: [{ tagId: 1, name: 'Dream pop', score: 90, origin: 'TRACK', tagType: 'GENRE' }], previewTags: [], tagDisplayStatus: 'CONFIRMED' });
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
});

afterEach(() => {
  cleanup();
  clearGenreGraphCache();
  vi.restoreAllMocks();
  authStore.clear();
});

describe('track detail', () => {
  it.each(['GENRE', 'STYLE', 'UNCLASSIFIED'])('opens a direct %s tag preview without additional catalog requests', async (tagType) => {
    catalogSubjectTagsService.importTrack.mockResolvedValue({ tagDisplayStatus: 'CONFIRMED', systemTags: [
      { tagId: 10, name: 'Direct tag', tagType, origin: 'TRACK', genreGraphNodeId: 'musicbrainz:genre:test' },
    ] });
    renderTrack();
    const button = await screen.findByRole('button', { name: '#Direct tag' });
    expect(genreGraphService.loadGenreGraph).not.toHaveBeenCalled();
    fireEvent.click(button);
    expect(await screen.findByRole('dialog', { name: 'Graph genre' })).toBeInTheDocument();
    expect(catalogSubjectTagsService.importTrack).toHaveBeenCalledTimes(1);
    expect(catalogSubjectTagsService.readStored).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('heading', { name: 'Track title' })).toBeInTheDocument();
  });

  it('allows clicking the first album tag before import completes and preserves its open preview after replacement', async () => {
    let finishImport;
    catalogSubjectTagsService.importTrack.mockReturnValue(new Promise((resolve) => { finishImport = resolve; }));
    catalogSubjectTagsService.readStored.mockResolvedValue({ tagDisplayStatus: 'CONFIRMED', systemTags: [
      { tagId: 11, name: 'Early album style', tagType: 'STYLE', origin: 'ALBUM', genreGraphNodeId: 'musicbrainz:genre:test' },
    ] });
    renderTrack();
    fireEvent.click(await screen.findByRole('button', { name: '#Early album style' }));
    expect(await screen.findByRole('dialog', { name: 'Graph genre' })).toBeInTheDocument();
    expect(screen.getByText('Based on album genres')).toBeInTheDocument();
    expect(catalogSubjectTagsService.importTrack).toHaveBeenCalledTimes(1);
    expect(catalogSubjectTagsService.readStored).toHaveBeenCalledTimes(1);
    await act(async () => finishImport({ tagDisplayStatus: 'CONFIRMED', systemTags: [
      { tagId: 12, name: 'Later direct genre', tagType: 'GENRE', origin: 'TRACK' },
    ] }));
    expect(screen.getByText('#Later direct genre')).toBeInTheDocument();
    expect(screen.queryByText('#Early album style')).not.toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Graph genre' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Close genre details' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('opens an album-origin tag returned by track import', async () => {
    catalogSubjectTagsService.importTrack.mockResolvedValue({ tagDisplayStatus: 'CONFIRMED', systemTags: [
      { tagId: 10, name: 'Inherited tag', tagType: 'UNCLASSIFIED', origin: 'ALBUM', genreGraphNodeId: 'musicbrainz:genre:test' },
    ] });
    renderTrack();
    fireEvent.click(await screen.findByRole('button', { name: '#Inherited tag' }));
    expect(await screen.findByRole('dialog', { name: 'Graph genre' })).toBeInTheDocument();
    expect(catalogSubjectTagsService.importTrack).toHaveBeenCalledTimes(1);
  });

  it.each(['CONFIRMED', 'PREVIEW'])('keeps %s tags without node IDs as original plain text', async (status) => {
    catalogSubjectTagsService.importTrack.mockResolvedValue(status === 'PREVIEW'
      ? { tagDisplayStatus: status, previewTags: [{ name: 'Original tag', source: 'LASTFM' }] }
      : { tagDisplayStatus: status, systemTags: [{ tagId: 10, name: 'Original tag', tagType: 'GENRE', origin: 'TRACK', genreGraphNodeId: null }] });
    renderTrack();
    fireEvent.click(await screen.findByText('#Original tag'));
    expect(screen.queryByRole('button', { name: '#Original tag' })).not.toBeInTheDocument();
    expect(genreGraphService.loadGenreGraph).not.toHaveBeenCalled();
  });

  it('shows an artwork skeleton while detail data is loading', () => {
    trackService.getDetailTrackById.mockReturnValue(new Promise(() => {}));
    renderTrack();

    expect(document.querySelector('.track-detail-card .track-detail-image.skeleton-block')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Track title' })).not.toBeInTheDocument();
  });

  it('loads confirmed tags for the track independently of its metadata', async () => {
    renderTrack();

    expect(await screen.findByText('#Dream pop')).toBeInTheDocument();
    const hero = screen.getByRole('heading', { name: 'Track title' }).closest('.track-detail-content');
    expect(within(hero).getByText('#Dream pop')).toBeInTheDocument();
    expect(within(hero).queryByRole('heading', { name: '#' })).not.toBeInTheDocument();
    expect(catalogSubjectTagsService.importTrack).toHaveBeenCalledWith('TRACK', 'track-1', expect.any(AbortSignal));
  });

  const albumResult = {
    tagDisplayStatus: 'CONFIRMED',
    systemTags: [
      { tagId: 2, name: 'Ambient', origin: 'ALBUM', tagType: 'GENRE' },
      { tagId: 3, name: 'UK', origin: 'ALBUM', tagType: 'COUNTRY' },
    ],
  };

  it.each(['direct', 'empty', 'failure'])('shows saved album genres during import and handles %s', async (outcome) => {
    let finishImport;
    catalogSubjectTagsService.importTrack.mockImplementation(() => new Promise((resolve, reject) => {
      finishImport = () => {
        if (outcome === 'failure') reject(new Error('Import failed'));
        else if (outcome === 'empty') resolve({ tagDisplayStatus: 'EMPTY' });
        else resolve({ tagDisplayStatus: 'CONFIRMED', systemTags: [{ tagId: 1, name: 'Rock', origin: 'TRACK', tagType: 'GENRE' }] });
      };
    }));
    let finishMetadata;
    trackService.getDetailTrackById.mockImplementation(() => new Promise((resolve) => {
      finishMetadata = () => resolve({ trackId: 'track-1', title: 'Track title', spotifyAlbumId: 'album-1' });
    }));
    catalogSubjectTagsService.readStored.mockResolvedValue(albumResult);
    renderTrack();
    expect(catalogSubjectTagsService.importTrack).toHaveBeenCalledTimes(1);
    expect(catalogSubjectTagsService.readStored).not.toHaveBeenCalled();
    await act(async () => finishMetadata());
    expect(catalogSubjectTagsService.readStored).toHaveBeenCalledWith('ALBUM', 'album-1', expect.any(AbortSignal));
    expect(await screen.findByText('#Ambient')).toBeInTheDocument();
    expect(screen.getByText('Based on album genres')).toBeInTheDocument();
    expect(screen.queryByText('#UK')).not.toBeInTheDocument();
    await act(async () => finishImport());
    if (outcome === 'direct') {
      expect(screen.getByText('#Rock')).toBeInTheDocument();
      expect(screen.queryByText('Based on album genres')).not.toBeInTheDocument();
    } else {
      expect(screen.getByText('#Ambient')).toBeInTheDocument();
    }
  });

  it.each(['success', 'failure'])('keeps direct genres after a late album %s', async (outcome) => {
    let finishAlbum;
    catalogSubjectTagsService.readStored.mockImplementation(() => new Promise((resolve, reject) => {
      finishAlbum = () => outcome === 'success' ? resolve(albumResult) : reject(new Error('Album missing'));
    }));
    renderTrack();
    expect(await screen.findByText('#Dream pop')).toBeInTheDocument();
    await act(async () => finishAlbum());
    expect(screen.getByText('#Dream pop')).toBeInTheDocument();
    expect(screen.queryByText('#Ambient')).not.toBeInTheDocument();
  });

  it('ignores outstanding tag responses after navigating to another track', async () => {
    let finishImport;
    let finishAlbum;
    catalogSubjectTagsService.importTrack.mockImplementationOnce(() => new Promise((resolve) => {
      finishImport = () => resolve(albumResult);
    }));
    catalogSubjectTagsService.readStored.mockImplementationOnce(() => new Promise((resolve) => {
      finishAlbum = () => resolve(albumResult);
    }));
    renderTrack();
    await screen.findByText('Track title');
    trackService.getDetailTrackById.mockResolvedValue({ trackId: 'track-2', title: 'Next' });
    fireEvent.click(screen.getByRole('link', { name: 'Next track' }));
    expect(await screen.findByText('#Dream pop')).toBeInTheDocument();
    await act(async () => { finishImport(); finishAlbum(); });
    expect(screen.queryByText('#Ambient')).not.toBeInTheDocument();
    expect(screen.getByText('#Dream pop')).toBeInTheDocument();
    expect(catalogSubjectTagsService.readStored).toHaveBeenCalledTimes(1);
  });

  it('keeps track details visible when tag import fails', async () => {
    catalogSubjectTagsService.importTrack.mockRejectedValue(new Error('Import failed'));
    renderTrack();

    expect(await screen.findByText('Track title')).toBeInTheDocument();
    expect(await screen.findByText('We could not load the tags.')).toHaveAttribute('role', 'alert');
    expect(await screen.findByText('No tag notes have been written yet.')).toBeInTheDocument();
  });

  it('opens the artist detail from its name and preserves the track return target', async () => {
    renderTrack();
    fireEvent.click(await screen.findByRole('link', { name: 'Artist' }));

    expect(await screen.findByText('Path: /artist/artist-1/artist')).toBeInTheDocument();
    expect(screen.getByText('Return: /track/track-1/track-title')).toBeInTheDocument();
  });

  it('opens the album detail from its name and preserves the track return target', async () => {
    renderTrack();
    fireEvent.click(await screen.findByRole('link', { name: 'Album' }));

    expect(await screen.findByText('Path: /album/album-1/album')).toBeInTheDocument();
    expect(screen.getByText('Return: /track/track-1/track-title')).toBeInTheDocument();
  });

  it('keeps names as text when the detail response has no destination IDs', async () => {
    trackService.getDetailTrackById.mockResolvedValue({ trackId: 'track-1', title: 'Track title', artistName: 'Artist', albumName: 'Album' });
    renderTrack();

    expect(await screen.findByText('Track title')).toBeInTheDocument();
    expect(screen.getByText('Artist', { selector: 'dd' })).toBeInTheDocument();
    expect(screen.getByText('Album', { selector: 'dd' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Artist' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Album' })).not.toBeInTheDocument();
  });

  it('replaces an old ID-only URL with the canonical title slug', async () => {
    renderTrack('/track/track-1');
    expect(await screen.findByText('Path: /track/track-1/track-title')).toBeInTheDocument();
    expect(trackService.getDetailTrackById).toHaveBeenCalledWith('track-1');
    expect(window.scrollTo).toHaveBeenCalledWith(0, 0);
  });
});

describe('track collection entry integration', () => {
  it('queries the track identity on demand and returns focus after closing the tag picker', async () => {
    authStore.setAccessToken('token');
    vi.spyOn(HTMLDialogElement.prototype, 'showModal').mockImplementation(function () { this.setAttribute('open', ''); });
    vi.spyOn(HTMLDialogElement.prototype, 'close').mockImplementation(function () { this.removeAttribute('open'); });
    const get = vi.spyOn(userTagCollectionService, 'getForSubject').mockResolvedValue({ userTags: [], savedCatalog: null });
    renderTrack();
    const save = await screen.findByRole('button', { name: 'Save to tags' });
    expect(get).not.toHaveBeenCalled();
    fireEvent.click(save);
    expect(await screen.findByRole('searchbox', { name: 'Search tags' })).toBeInTheDocument();
    expect(get).toHaveBeenCalledWith('TRACK', 'track-1', expect.any(AbortSignal));
    fireEvent.keyDown(screen.getByRole('searchbox', { name: 'Search tags' }), { key: 'Escape' });
    expect(save).toHaveFocus();
    expect(get).toHaveBeenCalledTimes(1);
  });
});
