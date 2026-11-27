import { ApiError } from '../api/client.js';
import { fileApi } from '../api/fileApi.js';
import { rowApi } from '../api/rowApi.js';
import { mergeChanges, sortedRows } from '../sync/merge.js';
import { toast } from '../ui/dom.js';
import { createBus } from '../utils/bus.js';
import { findColumn } from '../utils/url.js';

export const PILLS = {
  noWebsite: { label: 'No website' },
  noEmail: { label: 'No email' },
  unvisited: { label: 'Unvisited' },
  hot: { label: 'Hot' },
};

/**
 * The single source of truth for the open file (Observer pattern: the grid, drawer and toolbar
 * subscribe to "change" and never talk to each other).
 * Edits are optimistic: the UI changes at once, a PATCH is sent, and the server copy wins afterwards.
 */
export function createStore(fileId) {
  const bus = createBus();
  const state = {
    file: null,
    columns: [],
    settings: {},
    rows: new Map(),
    order: [],      // all rows sorted by position
    view: [],       // rows after search / pills / sort
    selected: new Set(),
    activeId: null,
    activeCol: null,
    search: '',
    pills: new Set(),
    sort: null,     // { col, dir: 'asc' | 'desc' }
    undo: [],
    dragging: false,
  };
  const inflight = new Map();   // rowId -> number of unfinished saves
  const queues = new Map();     // rowId -> promise chain, saves for one row run one after the other
  let widthTimer = null;

  const emit = () => bus.emit('change', state);

  // ---------- derived data ----------
  const websiteColumn = () => findColumn(state.columns, ['website', 'url', 'site', 'domain']);
  const emailColumn = () => findColumn(state.columns, ['email', 'e-mail']);
  const isEmpty = (v) => !v || !String(v).trim();

  function matches(row) {
    if (state.search) {
      const q = state.search.toLowerCase();
      if (!Object.values(row.data).some((v) => String(v ?? '').toLowerCase().includes(q))) return false;
    }
    if (state.pills.has('noWebsite')) {
      const c = websiteColumn();
      if (!c || !isEmpty(row.data[c])) return false;
    }
    if (state.pills.has('noEmail')) {
      const c = emailColumn();
      if (!c || !isEmpty(row.data[c])) return false;
    }
    if (state.pills.has('unvisited') && row.visited) return false;
    if (state.pills.has('hot') && row.status !== 'HOT') return false;
    return true;
  }

  function rebuild() {
    state.order = sortedRows(state.rows);
    let view = state.order.filter(matches);
    if (state.sort) {
      const { col, dir } = state.sort;
      const sign = dir === 'asc' ? 1 : -1;
      view = [...view].sort((a, b) => sign * String(a.data[col] ?? '').localeCompare(String(b.data[col] ?? ''), undefined, { numeric: true, sensitivity: 'base' }));
    }
    state.view = view;
    for (const id of [...state.selected]) if (!state.rows.has(id)) state.selected.delete(id);
    if (state.activeId && !state.rows.has(state.activeId)) state.activeId = null;
  }

  function counts() {
    const wc = websiteColumn();
    const ec = emailColumn();
    let noWebsite = 0; let noEmail = 0; let unvisited = 0; let hot = 0;
    for (const r of state.rows.values()) {
      if (wc && isEmpty(r.data[wc])) noWebsite++;
      if (ec && isEmpty(r.data[ec])) noEmail++;
      if (!r.visited) unvisited++;
      if (r.status === 'HOT') hot++;
    }
    return { noWebsite, noEmail, unvisited, hot };
  }

  const activeRow = () => state.rows.get(state.activeId) || null;
  const viewIndexOf = (id) => state.view.findIndex((r) => r.id === id);
  const colWidth = (col) => Math.max(70, Number(state.settings.widths?.[col]) || 180);

  // ---------- loading ----------
  function setFile(file) {
    state.file = file;
    state.columns = file.columns;
    state.settings = file.settings || {};
    if (!state.activeCol || !state.columns.includes(state.activeCol)) state.activeCol = state.columns[0] || null;
  }

  async function load() {
    const [file, rows] = await Promise.all([fileApi.get(fileId), rowApi.list(fileId)]);
    setFile(file);
    state.rows = new Map(rows.map((r) => [r.id, r]));
    rebuild();
    emit();
  }

  async function reloadRows() {
    const rows = await rowApi.list(fileId);
    state.rows = new Map(rows.map((r) => [r.id, r]));
    rebuild();
    emit();
  }

  /** Called by the poller with the server's changes since the last poll. */
  function applyChanges(changes) {
    let dirty = false;
    if (JSON.stringify(changes.columns) !== JSON.stringify(state.columns)) {
      state.columns = changes.columns;
      if (!state.columns.includes(state.activeCol)) state.activeCol = state.columns[0] || null;
      if (state.sort && !state.columns.includes(state.sort.col)) state.sort = null;
      dirty = true;
    }
    if (JSON.stringify(changes.settings || {}) !== JSON.stringify(state.settings) && !widthTimer && !state.dragging) {
      state.settings = changes.settings || {};
      dirty = true;
    }
    const pending = new Set([...inflight.entries()].filter(([, n]) => n > 0).map(([id]) => id));
    if (mergeChanges(state.rows, changes, pending)) dirty = true;
    if (dirty) {
      rebuild();
      emit();
    }
  }

  // ---------- view controls ----------
  function setSearch(q) {
    state.search = q.trim();
    rebuild();
    emit();
  }

  function togglePill(name) {
    if (state.pills.has(name)) state.pills.delete(name); else state.pills.add(name);
    rebuild();
    emit();
  }

  function clearFilters() {
    state.search = '';
    state.pills.clear();
    state.sort = null;
    rebuild();
    emit();
  }

  function cycleSort(col) {
    if (!state.sort || state.sort.col !== col) state.sort = { col, dir: 'asc' };
    else if (state.sort.dir === 'asc') state.sort = { col, dir: 'desc' };
    else state.sort = null;
    rebuild();
    emit();
  }

  function setActive(id, col) {
    state.activeId = id;
    if (col) state.activeCol = col;
    bus.emit('active', id);
    emit();
  }

  function moveActive(delta) {
    if (!state.view.length) return;
    const i = viewIndexOf(state.activeId);
    const next = Math.min(state.view.length - 1, Math.max(0, (i < 0 ? 0 : i + delta)));
    setActive(state.view[next].id);
    bus.emit('reveal', next);
  }

  function moveCol(delta) {
    const i = state.columns.indexOf(state.activeCol);
    const next = Math.min(state.columns.length - 1, Math.max(0, i + delta));
    state.activeCol = state.columns[next];
    emit();
  }

  function toggleSelect(id, on) {
    if (on ?? !state.selected.has(id)) state.selected.add(id); else state.selected.delete(id);
    emit();
  }

  function selectMany(ids, on) {
    ids.forEach((id) => (on ? state.selected.add(id) : state.selected.delete(id)));
    emit();
  }

  function clearSelection() {
    state.selected.clear();
    emit();
  }

  // ---------- editing ----------
  function applyLocal(row, patch) {
    const next = { ...row, data: { ...row.data } };
    if (patch.data) Object.assign(next.data, patch.data);
    if (patch.status !== undefined) next.status = patch.status === 'NONE' ? null : patch.status;
    if (patch.visited !== undefined) next.visited = patch.visited;
    return next;
  }

  /** Optimistic update of one row. patch = { data?, status?, visited? }. */
  function updateRow(id, patch, { undo = true } = {}) {
    const row = state.rows.get(id);
    if (!row) return Promise.resolve();
    const before = {};
    if (patch.data) before.data = Object.fromEntries(Object.keys(patch.data).map((k) => [k, row.data[k] ?? '']));
    if (patch.status !== undefined) before.status = row.status || 'NONE';
    if (patch.visited !== undefined) before.visited = row.visited;

    state.rows.set(id, applyLocal(row, patch));
    inflight.set(id, (inflight.get(id) || 0) + 1);
    rebuild();
    emit();

    const run = async () => {
      const local = state.rows.get(id);
      try {
        const saved = await rowApi.update(id, { version: local.version, ...patch });
        const stillQueued = (inflight.get(id) || 1) > 1;
        // while later edits are still queued, keep their optimistic values but take the new version
        const latest = state.rows.get(id);
        state.rows.set(id, stillQueued ? { ...saved, data: latest.data, status: latest.status, visited: latest.visited } : saved);
        if (undo) {
          state.undo.push({ id, before });
          if (state.undo.length > 50) state.undo.shift();
        }
      } catch (e) {
        if (e instanceof ApiError && e.status === 409 && e.body?.current) {
          state.rows.set(id, e.body.current);
          toast(`Updated by ${e.body.current.updatedByName || 'a teammate'}, your edit was not saved`, 'warn');
        } else {
          state.rows.set(id, row);
          toast(e.message, 'error');
        }
      } finally {
        inflight.set(id, inflight.get(id) - 1);
        if (inflight.get(id) <= 0) inflight.delete(id);
        rebuild();
        emit();
      }
    };
    const chain = (queues.get(id) || Promise.resolve()).then(run);
    queues.set(id, chain);
    chain.finally(() => { if (queues.get(id) === chain) queues.delete(id); });
    return chain;
  }

  function undoLast() {
    const last = state.undo.pop();
    if (!last || !state.rows.has(last.id)) {
      if (!last) toast('Nothing to undo');
      return;
    }
    updateRow(last.id, last.before, { undo: false });
    toast('Undid your last edit');
  }

  /** Status for the selection (or the active row). Pressing the same status again clears it. */
  async function setStatus(status, ids) {
    const targets = ids?.length ? ids : state.selected.size ? [...state.selected] : state.activeId ? [state.activeId] : [];
    if (!targets.length) return;
    if (targets.length === 1) {
      const row = state.rows.get(targets[0]);
      const next = row.status === status ? 'NONE' : status;
      return updateRow(row.id, { status: next });
    }
    return bulk(targets, 'SET_STATUS', status);
  }

  function toggleVisited(id) {
    const row = state.rows.get(id);
    if (row) updateRow(id, { visited: !row.visited });
  }

  async function bulk(ids, action, status) {
    try {
      await rowApi.bulk(fileId, ids, action, status);
      if (action === 'DELETE') {
        ids.forEach((id) => { state.rows.delete(id); state.selected.delete(id); });
        rebuild();
        emit();
      } else {
        await reloadRows();
      }
    } catch (e) {
      toast(e.message, 'error');
    }
  }

  async function addRow(afterId) {
    try {
      const row = await rowApi.create(fileId, afterId ?? null, {});
      state.rows.set(row.id, row);
      rebuild();
      state.activeId = row.id;
      emit();
      bus.emit('reveal', viewIndexOf(row.id));
      return row;
    } catch (e) {
      toast(e.message, 'error');
    }
  }

  async function addColumn(name, afterColumn) {
    try {
      setFile(await fileApi.addColumn(fileId, name, afterColumn));
      rebuild();
      emit();
    } catch (e) {
      toast(e.message, 'error');
    }
  }

  async function deleteColumn(name) {
    try {
      setFile(await fileApi.deleteColumn(fileId, name));
      if (state.sort?.col === name) state.sort = null;
      await reloadRows();
    } catch (e) {
      toast(e.message, 'error');
    }
  }

  // ---------- shared settings (column widths, wrap) ----------
  function persistSettings() {
    clearTimeout(widthTimer);
    widthTimer = setTimeout(async () => {
      widthTimer = null;
      try {
        await fileApi.update(fileId, { settings: state.settings });
      } catch {
        /* a failed width save is not worth a popup */
      }
    }, 600);
  }

  function setWidth(col, width, { persist = true } = {}) {
    state.settings = { ...state.settings, widths: { ...(state.settings.widths || {}), [col]: Math.round(width) } };
    if (persist) persistSettings();
    emit();
  }

  function setWrap(on) {
    state.settings = { ...state.settings, wrap: on };
    persistSettings();
    emit();
  }

  return {
    state, bus, load, reloadRows, applyChanges, setSearch, togglePill, clearFilters, cycleSort, setActive, moveActive, moveCol,
    toggleSelect, selectMany, clearSelection, updateRow, undoLast, setStatus, toggleVisited, bulk, addRow, addColumn,
    deleteColumn, setWidth, persistSettings, setWrap, counts, activeRow, viewIndexOf, colWidth, websiteColumn, emailColumn,
    onChange: (fn) => bus.on('change', fn),
  };
}
