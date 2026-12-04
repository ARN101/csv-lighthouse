import { fileApi } from '../api/fileApi.js';
import { rowApi } from '../api/rowApi.js';
import { createDrawer } from '../table/drawer.js';
import { createGrid } from '../table/grid.js';
import { createStore, PILLS } from '../table/store.js';
import { confirmDialog, promptDialog, toast } from '../ui/dom.js';
import { icon } from '../ui/icons.js';
import { escapeHtml } from '../utils/format.js';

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

  container.innerHTML = `
    <div class="editor">
      <div class="editor-bar">
        <a class="btn ghost icon-only" href="#/workspaces/${state.file.workspaceId}" aria-label="Back to workspace">${icon('left')}</a>
        <span class="title" title="${escapeHtml(state.file.fileName)}">${escapeHtml(state.file.fileName)}</span>
        <div class="search"><label class="sr-only" for="search">Search leads</label>${icon('search')}<input id="search" type="search" placeholder="Search all columns" autocomplete="off"></div>
        <div class="pills" id="pills" role="group" aria-label="Quick filters"></div>
      </div>
      <div class="editor-bar" role="toolbar" aria-label="Table tools">
        <button class="btn small" id="add-row">${icon('plus')} Row</button>
        <button class="btn small" id="add-col">${icon('plus')} Column</button>
        <button class="btn small" id="wrap" aria-pressed="false">${icon('rows')} Wrap text</button>
        <button class="btn small" id="undo">${icon('undo')} Undo</button>
        <button class="btn small" id="drawer-toggle" aria-pressed="false">${icon('panel')} Details</button>
        <span class="small muted" id="count" style="margin-left:auto" aria-live="polite"></span>
      </div>
      <div class="editor-main">
        <div id="grid"></div>
        <aside class="drawer" id="drawer" aria-label="Lead details" hidden></aside>
      </div>
    </div>`;

  const $ = (sel) => container.querySelector(sel);
  const grid = createGrid($('#grid'), store);
  const drawer = createDrawer($('#drawer'), store);
  $('#grid').style.cssText = 'flex:1;min-width:0';
  $('#count').textContent = `${state.view.length.toLocaleString()} leads`;

  $('#search').addEventListener('input', (e) => store.setSearch(e.target.value));
  $('#pills').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-pill]');
    if (btn) store.togglePill(btn.dataset.pill);
  });
  return () => {
    grid.destroy?.();
    drawer.destroy?.();
  };
}
