import { useEffect, useState } from 'react';
import { catalogSubjectTagsService } from '../services/catalogSubjectTagsService.js';

export default function useSubjectTags(subjectType, spotifyId, load = catalogSubjectTagsService.load) {
  const subjectKey = `${subjectType}:${spotifyId}`;
  const [state, setState] = useState({ subjectKey: null, tags: null, loading: true, error: false });

  useEffect(() => {
    if (!spotifyId) return undefined;
    const controller = new AbortController();
    let active = true;
    setState({ subjectKey, tags: null, loading: true, error: false });

    load(subjectType, spotifyId, controller.signal)
      .then((tags) => { if (active) setState({ subjectKey, tags, loading: false, error: false }); })
      .catch(() => { if (active) setState({ subjectKey, tags: null, loading: false, error: true }); });

    return () => { active = false; controller.abort(); };
  }, [load, subjectKey, spotifyId, subjectType]);

  return state.subjectKey === subjectKey ? state : { tags: null, loading: true, error: false };
}
