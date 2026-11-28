import { fileApi } from '../api/fileApi.js';
import { rowApi } from '../api/rowApi.js';
import { createPoller } from '../sync/poller.js';
import { openBatchOpener } from '../table/links.js';
import { openCleanModal } from '../table/clean-modal.js';
import { createDrawer } from '../table/drawer.js';
import { openExportModal } from '../table/export-modal.js';
import { createGrid } from '../table/grid.js';
import { createStore, PILLS } from '../table/store.js';
import { confirmDialog, promptDialog, toast } from '../ui/dom.js';
import { icon } from '../ui/icons.js';
import { escapeHtml, formatTime } from '../utils/format.js';

export async function render(container, { id }) {
  container.innerHTML = `<div class="page"><p class="muted">Loading file...</p></div>`;
  const store = createStore(id);
  try {
    await store.load();
  } catch (e) {
    container.innerHTML = `<div class="page"><div class="form-error">${escapeHtml(e.message)}</div><a href="#/workspaces">Back to workspaces</a></div>`;
    return;
  }
  const { state } = store;
  const startedAt = new Date();

  container.innerHTML = `
    <div class="editor">
      <div class="editor-bar">
        <a class="btn ghost icon-only" href="#/workspaces/${state.file.workspaceId}" aria-label="Back to workspace">${icon('left')}</a>
        <span class="title" title="${escapeHtml(state.file.fileName)}">${escapeHtml(state.file.fileName)}</span>
        <div class="search"><label class="sr-only" for="search">Search leads</label>${icon('search')}<input id="search" type="search" placeholder="Search all columns" autocomplete="off"></div>
        <div class="pills" id="pills" role="group" aria-label="Quick filters"></div>
        <span class="sync" id="sync" role="status"><span class="dot"></span><span id="sync-text">Synced</span></span>
      </div>
      <div class="editor-bar" role="toolbar" aria-label="Table tools">
        <button class="btn small" id="add-row">${icon('plus')} Row</button>
        <button class="btn small" id="add-col">${icon('plus')} Column</button>
        <button class="btn small" id="wrap" aria-pressed="false">${icon('rows')} Wrap text</button>
        <button class="btn small" id="undo">${icon('undo')} Undo</button>
        <button class="btn small" id="clean">${icon('sparkles')} Clean data</button>
        <button class="btn small" id="batch">${icon('external')} Batch open</button>
        <button class="btn small" id="export">${icon('download')} Export</button>
        <button class="btn small" id="resume" hidden>${icon('history')} Resume</button>
        <button class="btn small" id="drawer-toggle" aria-pressed="false">${icon('panel')} Details</button>
        <span class="small muted" id="count" style="margin-left:auto" aria-live="polite"></span>
      </div>
      <div class="bulkbar" id="bulkbar" hidden></div>
      <div class="editor-main">
        <div id="grid"></div>
        <aside class="drawer" id="drawer" aria-label="Lead details" hidden></aside>
      </div>
    </div>`;

  const $ = (sel) => container.querySelector(sel);
  const grid = createGrid($('#grid'), store);
  const drawer = createDrawer($('#drawer'), store);
  $('#grid').style.cssText = 'flex:1;min-width:0';

  // ---------- toolbar ----------
  const pillsEl = $('#pills');
  function renderChrome() {
    const counts = store.counts();
    pillsEl.innerHTML = Object.entries(PILLS).map(([key, p]) =>
      `<button class="pill" data-pill="${key}" aria-pressed="${state.pills.has(key)}">${p.label} (${counts[key]})</button>`).join('');
    $('#wrap').setAttribute('aria-pressed', String(Boolean(state.settings.wrap)));
    $('#undo').disabled = state.undo.length === 0;
    $('#count').textContent = `${state.view.length.toLocaleString()} of ${state.rows.size.toLocaleString()} leads`;
    const bar = $('#bulkbar');
    bar.hidden = state.selected.size === 0;
    if (state.selected.size) {
      bar.innerHTML = `<strong>${state.selected.size} selected</strong>
        <button class="btn small" data-bulk="visit">${icon('check')} Mark visited</button>
        <button class="btn small" data-bulk="HOT">${icon('flame')} Hot</button>
        <button class="btn small" data-bulk="FOLLOW_UP">${icon('clock')} Follow-up</button>
        <button class="btn small" data-bulk="DISQUALIFIED">${icon('ban')} Disqualified</button>
        <button class="btn small" data-bulk="NONE">Clear status</button>
        <button class="btn small danger" data-bulk="delete">${icon('trash')} Delete</button>
        <button class="btn small ghost" data-bulk="clear">Clear selection</button>`;
    }
    $('#drawer-toggle').setAttribute('aria-pressed', String(drawer.isOpen()));
  }
  store.onChange(renderChrome);
  renderChrome();

  let searchTimer;
  $('#search').addEventListener('input', (e) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => store.setSearch(e.target.value), 150);
  });
  pillsEl.addEventListener('click', (e) => {
    const pill = e.target.closest('[data-pill]');
    if (pill) store.togglePill(pill.dataset.pill);
  });
  $('#add-row').onclick = () => store.addRow(state.activeId);
  $('#add-col').onclick = async () => {
    const name = await promptDialog('Add column', 'Column name');
    if (name) store.addColumn(name, state.activeCol);
  };
  $('#wrap').onclick = () => store.setWrap(!state.settings.wrap);
  $('#undo').onclick = () => store.undoLast();
  $('#clean').onclick = () => openCleanModal(store, id);
  $('#batch').onclick = () => openBatchOpener(store);
  $('#export').onclick = () => openExportModal(store, id);
  $('#drawer-toggle').onclick = () => { drawer.toggle(); renderChrome(); };
  $('#grid').addEventListener('toggle-drawer', () => { drawer.toggle(); renderChrome(); });
  $('#grid').addEventListener('delete-column', async (e) => {
    if (await confirmDialog(`Delete column "${e.detail}" and its values for everyone?`, 'Delete', true)) store.deleteColumn(e.detail);
  });

  $('#bulkbar').addEventListener('click', async (e) => {
    const b = e.target.closest('[data-bulk]');
    if (!b) return;
    const ids = [...state.selected];
    const kind = b.dataset.bulk;
    if (kind === 'clear') store.clearSelection();
    else if (kind === 'visit') store.bulk(ids, 'MARK_VISITED');
    else if (kind === 'delete') {
      if (await confirmDialog(`Delete ${ids.length} selected rows for everyone?`, 'Delete', true)) store.bulk(ids, 'DELETE');
    } else store.bulk(ids, 'SET_STATUS', kind);
  });

  // ---------- resume where I left off ----------
  let saveTimer;
  store.bus.on('active', (rowId) => {
    clearTimeout(saveTimer);
    saveTimer = setTimeout(() => {
      const index = state.order.findIndex((r) => r.id === rowId);
      if (index >= 0) fileApi.saveProgress(id, index).catch(() => {});
    }, 1500);
  });
  try {
    const { lastRowIndex } = await fileApi.getProgress(id);
    if (lastRowIndex > 0 && lastRowIndex < state.order.length) {
      const resume = $('#resume');
      resume.hidden = false;
      resume.textContent = `Resume at row ${lastRowIndex + 1}`;
      resume.onclick = () => {
        store.clearFilters();
        $('#search').value = '';
        const row = state.order[lastRowIndex];
        store.setActive(row.id);
        grid.scrollToIndex(store.viewIndexOf(row.id));
        $('#grid').focus();
      };
      const t = toast(`You left off at row ${lastRowIndex + 1}.`, 'info', 8000);
      const go = document.createElement('button');
      go.className = 'btn small';
      go.textContent = 'Resume';
      go.onclick = () => { resume.click(); t.remove(); };
      t.appendChild(go);
    }
  } catch { /* progress is optional */ }

  // ---------- polling: other members' changes show up within 5 seconds ----------
  const syncEl = $('#sync');
  const syncText = $('#sync-text');
  const poller = createPoller({
    since: startedAt,
    fetchChanges: (since) => rowApi.changes(id, since),
    onChanges: (changes) => store.applyChanges(changes),
    onStatus: ({ online, at }) => {
      syncEl.classList.toggle('offline', !online);
      syncText.textContent = online ? `Synced ${formatTime(at)}` : 'Offline, retrying...';
    },
  });
  poller.start();
  const onVisible = () => { if (!document.hidden) poller.pollNow(); };
  document.addEventListener('visibilitychange', onVisible);

  $('#grid').focus();
  return () => {
    poller.stop();
    clearTimeout(saveTimer);
    document.removeEventListener('visibilitychange', onVisible);
    grid.destroy();
  };
}
