import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useGenreGraph } from './useGenreGraph.js';
import { loadGenreGraph } from '../../services/genreGraphService.js';
import { clearGenreGraphCache } from './graphCache.js';
import { LAYOUT_VERSION } from './layoutSnapshot.js';
vi.mock('../../services/genreGraphService.js', () => ({ loadGenreGraph: vi.fn() }));
afterEach(() => { cleanup(); clearGenreGraphCache(); vi.unstubAllGlobals(); vi.clearAllMocks(); });
const raw = { schemaVersion: 1, graphVersion: 'v1', completeness: 'PARTIAL', nodes: [{ id: 'a', name: 'A' }], edges: [] };
describe('genre loading lifecycle', () => {
  const positions = [{ id: 'a', x: 1, y: 2 }];
  const withLayout = () => ({ ...raw, layout: { graphVersion: raw.graphVersion, layoutVersion: LAYOUT_VERSION, positions } });
  it('defers all loading until enabled and reuses the completed snapshot for the full map', async () => {
    loadGenreGraph.mockResolvedValue(withLayout());
    const preview = renderHook(({ enabled }) => useGenreGraph(enabled), { initialProps: { enabled: false } });
    expect(loadGenreGraph).not.toHaveBeenCalled();
    preview.rerender({ enabled: true });
    await waitFor(() => expect(preview.result.current.status).toBe('ready'));
    const graph = preview.result.current.graph;
    preview.unmount();
    const fullMap = renderHook(() => useGenreGraph());
    expect(fullMap.result.current.graph).toBe(graph);
    expect(fullMap.result.current.positions).toEqual(positions);
    expect(loadGenreGraph).toHaveBeenCalledTimes(1);
  });
  it('uses shipped positions and reuses the completed snapshot on remount without fetch or Worker', async () => {
    const Worker = vi.fn(); vi.stubGlobal('Worker', Worker);
    loadGenreGraph.mockResolvedValue(withLayout());
    const first = renderHook(useGenreGraph);
    await waitFor(() => expect(first.result.current.status).toBe('ready'));
    const graph = first.result.current.graph;
    expect(first.result.current.positions).toEqual(positions);
    first.unmount();
    const second = renderHook(useGenreGraph);
    expect(second.result.current.status).toBe('ready');
    expect(second.result.current.graph).toBe(graph);
    expect(loadGenreGraph).toHaveBeenCalledTimes(1);
    expect(Worker).not.toHaveBeenCalled();
  });
  it('bypasses the memory cache on retry and adopts the new graph version', async () => {
    loadGenreGraph.mockResolvedValueOnce(withLayout()).mockResolvedValueOnce({
      ...withLayout(), graphVersion: 'v2', layout: { ...withLayout().layout, graphVersion: 'v2' },
    });
    const { result } = renderHook(useGenreGraph);
    await waitFor(() => expect(result.current.status).toBe('ready'));
    act(() => result.current.retry());
    await waitFor(() => expect(result.current.graph.graphVersion).toBe('v2'));
    expect(loadGenreGraph).toHaveBeenCalledTimes(2);
  });
  it.each([
    layout => ({ ...layout, graphVersion: 'old' }),
    layout => ({ ...layout, layoutVersion: -1 }),
    layout => ({ ...layout, positions: [] }),
    layout => ({ ...layout, positions: [{ id: 'a', x: NaN, y: 2 }] }),
  ])('falls back to Worker for incompatible or invalid shipped positions', async change => {
    const workers = [];
    vi.stubGlobal('Worker', class { constructor() { this.postMessage = vi.fn(); this.terminate = vi.fn(); workers.push(this); } });
    loadGenreGraph.mockResolvedValue({ ...raw, layout: change(withLayout().layout) });
    const { result } = renderHook(useGenreGraph);
    await waitFor(() => expect(workers).toHaveLength(1));
    act(() => workers[0].onmessage({ data: { positions } }));
    expect(result.current.status).toBe('ready');
    expect(result.current.positions).toEqual(positions);
  });
  it('waits for layout, retains partial status and terminates the worker', async () => {
    const workers = [];
    vi.stubGlobal('Worker', class { constructor() { this.postMessage = vi.fn(); this.terminate = vi.fn(); workers.push(this); } });
    loadGenreGraph.mockResolvedValue(raw);
    const { result, unmount } = renderHook(useGenreGraph);
    await waitFor(() => expect(workers).toHaveLength(1));
    expect(result.current.status).toBe('loading');
    act(() => workers[0].onmessage({ data: { positions: [{ id: 'a', x: 1, y: 2 }] } }));
    expect(result.current.graph.completeness).toBe('PARTIAL');
    expect(result.current.status).toBe('ready');
    expect(workers[0].terminate).toHaveBeenCalled();
    unmount();
    expect(loadGenreGraph.mock.calls[0][0].aborted).toBe(true);
    const again = renderHook(useGenreGraph);
    expect(again.result.current.status).toBe('ready');
    expect(loadGenreGraph).toHaveBeenCalledTimes(1);
  });
  it('ignores responses arriving after unmount', async () => {
    let finish;
    loadGenreGraph.mockReturnValue(new Promise(resolve => { finish = resolve; }));
    const Worker = vi.fn(); vi.stubGlobal('Worker', Worker);
    const { unmount } = renderHook(useGenreGraph); unmount();
    await act(async () => finish(raw));
    expect(Worker).not.toHaveBeenCalled();
    loadGenreGraph.mockResolvedValue({ ...raw, nodes: [] });
    const next = renderHook(useGenreGraph);
    await waitFor(() => expect(next.result.current.status).toBe('ready'));
    expect(loadGenreGraph).toHaveBeenCalledTimes(2);
  });
  it('retries a failed load and represents an empty snapshot without starting a worker', async () => {
    loadGenreGraph.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ ...raw, nodes: [] });
    const { result } = renderHook(useGenreGraph);
    await waitFor(() => expect(result.current.status).toBe('error'));
    act(() => result.current.retry());
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.graph.nodes).toEqual([]);
  });
  it('does not cache failed Worker results and terminates pending layout on unmount', async () => {
    const workers = [];
    vi.stubGlobal('Worker', class { constructor() { this.postMessage = vi.fn(); this.terminate = vi.fn(); workers.push(this); } });
    loadGenreGraph.mockResolvedValue(raw);
    const first = renderHook(useGenreGraph);
    await waitFor(() => expect(workers).toHaveLength(1));
    act(() => workers[0].onmessage({ data: { error: true } }));
    expect(first.result.current.status).toBe('error');
    first.unmount();
    const second = renderHook(useGenreGraph);
    await waitFor(() => expect(workers).toHaveLength(2));
    second.unmount();
    expect(workers[1].terminate).toHaveBeenCalled();
    act(() => workers[1].onmessage({ data: { positions } }));
    loadGenreGraph.mockResolvedValue(withLayout());
    const third = renderHook(useGenreGraph);
    await waitFor(() => expect(third.result.current.status).toBe('ready'));
    expect(loadGenreGraph).toHaveBeenCalledTimes(3);
  });
});
