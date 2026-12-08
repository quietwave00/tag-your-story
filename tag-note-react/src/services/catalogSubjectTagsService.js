import { apiClient } from './apiClient.js';

const TAG_PATHS = {
  TRACK: 'tracks',
  ALBUM: 'albums',
};

export const catalogSubjectTagsService = {
  async importTrack(subjectType, spotifyId, signal) {
    const result = await apiClient.post('/api/catalog/import', { subjectType, spotifyId }, { signal });
    return result.track;
  },

  readStored(subjectType, spotifyId, signal) {
    const path = TAG_PATHS[subjectType];
    return apiClient.get(`/api/catalog/${path}/${encodeURIComponent(spotifyId)}/tags`, { signal });
  },

  async load(subjectType, spotifyId, signal) {
    if (!TAG_PATHS[subjectType]) throw new Error(`Unsupported catalog subject type: ${subjectType}`);

    await apiClient.post('/api/catalog/import', { subjectType, spotifyId }, { signal });
    if (signal?.aborted) throw signal.reason ?? new Error('Catalog tag request aborted');
    return catalogSubjectTagsService.readStored(subjectType, spotifyId, signal);
  },
};
