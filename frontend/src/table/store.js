import { fileApi } from '../api/fileApi.js';
import { rowApi } from '../api/rowApi.js';
import { bus } from '../utils/bus.js';

export const PILLS = {
  noWebsite: { label: 'No website' },
  noEmail: { label: 'No email' },
  unvisited: { label: 'Unvisited' },
  hot: { label: 'Hot' },
};

export function createStore(fileId) {
  const state = {
    file: null,
    rows: new Map(),
    order: [],
    view: [],
    selected: new Set(),
    pills: new Set(),
    search: '',
    undo: [],
    settings: { wrap: false },
    activeId: null,
  };

  const listeners = new Set();
  const notify = () => {
    listeners.forEach((fn) => fn());
    bus.emit('store:change', state);
  };

  function recomputeView() {
    const q = state.search.trim().toLowerCase();
    state.view = state.order.filter((id) => {
      const r = state.rows.get(id);
      if (!r) return false;
      if (state.pills.has('unvisited') && r.visited) return false;
      if (state.pills.has('hot') && r.status !== 'HOT') return false;
      if (!q) return true;
      return Object.values(r.data || {}).some((v) => String(v || '').toLowerCase().includes(q));
    });
  }

  return {
    state,
    onChange(fn) {
      listeners.add(fn);
      return () => listeners.delete(fn);
    },
    async load() {
      state.file = await fileApi.get(fileId);
      const rows = await rowApi.list(fileId);
      state.rows.clear();
      state.order = [];
      for (const r of rows) {
        state.rows.set(r.id, r);
        state.order.push(r.id);
      }
      recomputeView();
      notify();
    },
    setSearch(q) {
      state.search = q;
      recomputeView();
      notify();
    },
    togglePill(key) {
      if (state.pills.has(key)) state.pills.delete(key);
      else state.pills.add(key);
      recomputeView();
      notify();
    },
    counts() {
      let unvisited = 0;
      let hot = 0;
      for (const id of state.order) {
        const r = state.rows.get(id);
        if (!r.visited) unvisited++;
        if (r.status === 'HOT') hot++;
      }
      return { noWebsite: 0, noEmail: 0, unvisited, hot };
    },
    async patchRow(rowId, patch) {
      const updated = await rowApi.update(rowId, patch);
      state.rows.set(rowId, updated);
      recomputeView();
      notify();
    },
  };
}
