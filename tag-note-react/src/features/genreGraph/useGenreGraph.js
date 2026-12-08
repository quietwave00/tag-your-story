import { useEffect, useState } from 'react';
import { loadGenreGraph } from '../../services/genreGraphService.js';
import { normalizeGraph } from './model.js';
import { LAYOUT_VERSION, readLayoutSnapshot } from './layoutSnapshot.js';
import { cacheGenreGraph, clearGenreGraphCache, getGenreGraphCache } from './graphCache.js';

export function useGenreGraph(enabled = true) {
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState(() => getGenreGraphCache() || { status: 'loading' });
  useEffect(() => {
    if (!enabled) return undefined;
    const cached = getGenreGraphCache();
    if (cached) { setState(cached); return; }
    const controller = new AbortController();
    let worker;
    const started = performance.now();
    function ready(graph, positions) {
      if (controller.signal.aborted) return;
      const value = { status: 'ready', graph, positions, elapsed: performance.now() - started };
      cacheGenreGraph(value);
      setState(value);
    }
    loadGenreGraph(controller.signal).then(raw => {
      if (controller.signal.aborted) return;
      const graph = normalizeGraph(raw);
      if (!graph.nodes.length) { ready(graph, []); return; }
      const positions = readLayoutSnapshot(raw.layout, graph);
      if (positions) { ready(graph, positions); return; }
      worker = new Worker(new URL('./layout.worker.js', import.meta.url), { type: 'module' });
      worker.onmessage = ({ data }) => {
        if (controller.signal.aborted) return;
        const positions = !data.error && readLayoutSnapshot({ graphVersion: graph.graphVersion, layoutVersion: LAYOUT_VERSION, positions: data.positions }, graph);
        if (positions) ready(graph, positions);
        else setState({ status: 'error' });
        worker.terminate();
      };
      worker.onerror = () => { if (!controller.signal.aborted) setState({ status: 'error' }); worker.terminate(); };
      worker.postMessage({ nodes: graph.nodes, edges: graph.edges, components: graph.components });
    }).catch(() => { if (!controller.signal.aborted) setState({ status: 'error' }); });
    return () => { controller.abort(); worker?.terminate(); };
  }, [attempt, enabled]);
  return { ...state, retry: () => { clearGenreGraphCache(); setState({ status: 'loading' }); setAttempt(a => a + 1); } };
}
