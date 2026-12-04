import { icon, STATUS_ICONS } from '../ui/icons.js';
import { escapeHtml, STATUS_LABELS } from '../utils/format.js';
import { isEmailString, isUrlString, normalizeUrl } from '../utils/url.js';

const SEL_W = 40;
const NUM_W = 56;
const STATUS_W = 132;
const VISIT_W = 104;
const BUFFER = 8;

/**
 * Virtual grid: only the rows that are on screen exist in the DOM, so 50,000 rows stay fast.
 * Rows have a fixed height (34px, or 58px in wrap mode), so the visible window is plain arithmetic.
 */
export function createGrid(container, store) {
  container.classList.add('grid-scroll');
  container.tabIndex = 0;
  container.setAttribute('role', 'grid');
  container.setAttribute('aria-label', 'Lead table. Arrow keys move, Enter edits, 1 2 3 set status, V toggles visited.');
  container.innerHTML = '<div class="grid-head" role="row"></div><div class="grid-spacer"><div class="grid-window"></div></div>';
  const head = container.querySelector('.grid-head');
  const spacer = container.querySelector('.grid-spacer');
  const win = container.querySelector('.grid-window');

  let editing = null;      // { id, col, input }
  let dirtyWhileEditing = false;
  let frame = 0;
  let lastSelectedIndex = -1;

  const rowHeight = () => (store.state.settings.wrap ? 58 : 34);
  const dataWidth = () => store.state.columns.reduce((sum, c) => sum + store.colWidth(c), 0);
  const totalWidth = () => SEL_W + NUM_W + STATUS_W + VISIT_W + dataWidth();

  // ---------- rendering ----------
  function cellHtml(value) {
    const v = value ?? '';
    if (isUrlString(v)) {
      return `<a href="${escapeHtml(normalizeUrl(v))}" target="_blank" rel="noopener noreferrer" data-act="link" title="${escapeHtml(v)}">${escapeHtml(v)}</a>`;
    }
    if (isEmailString(v)) return `<a href="mailto:${escapeHtml(v.trim())}" data-act="mail" title="${escapeHtml(v)}">${escapeHtml(v)}</a>`;
    return `<span title="${escapeHtml(v)}">${escapeHtml(v)}</span>`;
  }

  function statusBadge(status) {
    const key = status || 'NONE';
    const label = status ? STATUS_LABELS[status] : 'Set status';
    return `<span class="status-badge ${key}">${status ? icon(STATUS_ICONS[status]) : ''}${label}</span>`;
  }

  function rowHtml(row, index) {
    const { state } = store;
    const selected = state.selected.has(row.id);
    const active = state.activeId === row.id;
    const cells = state.columns.map((c) => {
      const isActive = active && state.activeCol === c;
      return `<div class="g-cell c-data${isActive ? ' active-cell' : ''}" role="gridcell" data-col="${escapeHtml(c)}" style="width:${store.colWidth(c)}px">${cellHtml(row.data[c])}</div>`;
    }).join('');
    const edited = row.updatedByName ? `Last edited by ${row.updatedByName}` : '';
    return `<div class="g-row${selected ? ' selected' : ''}${active ? ' active' : ''}${row.visited ? ' visited' : ''}" role="row" data-id="${row.id}" aria-selected="${selected}">
      <div class="g-cell c-sel" style="width:${SEL_W}px"><input type="checkbox" data-act="sel" ${selected ? 'checked' : ''} aria-label="Select row ${index + 1}"></div>
      <div class="g-cell c-num" style="width:${NUM_W}px" title="${escapeHtml(edited)}">${index + 1}</div>
      <div class="g-cell c-status" style="width:${STATUS_W}px"><button class="status-btn" data-act="status" aria-label="Status: ${row.status ? STATUS_LABELS[row.status] : 'none'}. Click to change">${statusBadge(row.status)}</button></div>
      <div class="g-cell c-visit" style="width:${VISIT_W}px"><button class="visit-btn${row.visited ? ' on' : ''}" data-act="visit" aria-pressed="${row.visited}">${icon(row.visited ? 'check' : 'eye')} ${row.visited ? 'Visited' : 'Unvisited'}</button></div>
      ${cells}</div>`;
  }

  function headHtml() {
    const { state } = store;
    const allSelected = state.view.length > 0 && state.view.every((r) => state.selected.has(r.id));
    const cols = state.columns.map((c) => {
      const sorted = state.sort?.col === c ? state.sort.dir : null;
      return `<div class="h-cell" role="columnheader" data-col="${escapeHtml(c)}" style="width:${store.colWidth(c)}px" aria-sort="${sorted ? (sorted === 'asc' ? 'ascending' : 'descending') : 'none'}">
        <button class="h-label" data-act="sort" title="Sort by ${escapeHtml(c)}">${escapeHtml(c)}${sorted ? (sorted === 'asc' ? ' ▲' : ' ▼') : ''}</button>
        <button class="btn ghost small icon-only h-del" data-act="del-col" aria-label="Delete column ${escapeHtml(c)}">${icon('x')}</button>
        <span class="h-resize" data-act="resize" title="Drag to resize, double-click to fit"></span></div>`;
    }).join('');
    return `<div class="h-cell c-sel" style="width:${SEL_W}px"><input type="checkbox" data-act="sel-all" ${allSelected ? 'checked' : ''} aria-label="Select all rows in view"></div>
      <div class="h-cell" style="width:${NUM_W}px">#</div>
      <div class="h-cell" style="width:${STATUS_W}px">Status</div>
      <div class="h-cell" style="width:${VISIT_W}px">Visited</div>${cols}`;
  }

  function renderWindow() {
    frame = 0;
    const { state } = store;
    const h = rowHeight();
    const first = Math.max(0, Math.floor(container.scrollTop / h) - BUFFER);
    const last = Math.min(state.view.length, Math.ceil((container.scrollTop + container.clientHeight) / h) + BUFFER);
    win.style.top = `${first * h}px`;
    win.style.width = `${totalWidth()}px`;
    win.innerHTML = state.view.slice(first, last).map((row, i) => rowHtml(row, first + i)).join('');
  }

  function render() {
    const { state } = store;
    const hadFocus = container.contains(document.activeElement);
    container.classList.toggle('wrap', Boolean(state.settings.wrap));
    head.style.width = `${totalWidth()}px`;
    head.innerHTML = headHtml();
    spacer.style.height = `${state.view.length * rowHeight()}px`;
    spacer.style.width = `${totalWidth()}px`;
    container.setAttribute('aria-rowcount', String(state.view.length));
    renderWindow();
    if (hadFocus && !container.contains(document.activeElement)) container.focus({ preventScroll: true });
    let empty = container.querySelector('.grid-empty');
    if (!state.view.length) {
      if (!empty) {
        empty = document.createElement('div');
        empty.className = 'grid-empty';
        container.appendChild(empty);
      }
      empty.textContent = state.rows.size ? 'No rows match the current search or filters.' : 'This file has no rows yet. Use "Add row".';
    } else if (empty) {
      empty.remove();
    }
  }

  function schedule() {
    if (!frame) frame = requestAnimationFrame(renderWindow);
  }

  function scrollToIndex(i) {
    const h = rowHeight();
    const top = i * h;
    if (top < container.scrollTop) container.scrollTop = top;
    else if (top + h > container.scrollTop + container.clientHeight - 38) container.scrollTop = top + h - container.clientHeight + 38 + 2;
    renderWindow();
  }

  // ---------- inline editing ----------
  function startEdit(id, col) {
    const row = store.state.rows.get(id);
    if (!row || !col) return;
    const idx = store.viewIndexOf(id);
    if (idx < 0) return;
    scrollToIndex(idx);
    const cell = win.querySelector(`.g-row[data-id="${id}"] .g-cell[data-col="${CSS.escape(col)}"]`);
    if (!cell) return;
    const input = document.createElement('input');
    input.className = 'cell-edit';
    input.type = 'text';
    input.value = row.data[col] ?? '';
    input.setAttribute('aria-label', `Edit ${col}`);
    cell.classList.add('editing');
    cell.innerHTML = '';
    cell.appendChild(input);
    editing = { id, col, input, original: input.value };
    input.focus();
    input.select();
    input.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') { e.preventDefault(); stopEdit(true); container.focus(); store.moveActive(1); }
      else if (e.key === 'Escape') { e.preventDefault(); stopEdit(false); container.focus(); }
      else if (e.key === 'Tab') { e.preventDefault(); stopEdit(true); store.moveCol(e.shiftKey ? -1 : 1); container.focus(); }
      e.stopPropagation();
    });
    input.addEventListener('blur', () => stopEdit(true));
  }

  function stopEdit(save) {
    if (!editing) return;
    const { id, col, input, original } = editing;
    editing = null;
    const value = input.value;
    if (save && value !== original) store.updateRow(id, { data: { [col]: value } });
    if (dirtyWhileEditing || !save || value === original) {
      dirtyWhileEditing = false;
      render();
    }
  }

  // ---------- events ----------
  container.addEventListener('scroll', schedule, { passive: true });

  container.addEventListener('click', (e) => {
    const act = e.target.closest('[data-act]');
    const rowEl = e.target.closest('.g-row');
    if (rowEl && !act) {
      const cell = e.target.closest('.g-cell');
      store.setActive(Number(rowEl.dataset.id), cell?.dataset.col);
      return;
    }
    if (!act) return;
    const name = act.dataset.act;
    const id = rowEl ? Number(rowEl.dataset.id) : null;
    if (name === 'sel') {
      const idx = store.viewIndexOf(id);
      if (e.shiftKey && lastSelectedIndex >= 0) {
        const [a, b] = [Math.min(idx, lastSelectedIndex), Math.max(idx, lastSelectedIndex)];
        store.selectMany(store.state.view.slice(a, b + 1).map((r) => r.id), act.checked);
      } else {
        store.toggleSelect(id, act.checked);
      }
      lastSelectedIndex = idx;
    } else if (name === 'sel-all') {
      store.selectMany(store.state.view.map((r) => r.id), act.checked);
    } else if (name === 'status') {
      const row = store.state.rows.get(id);
      const order = [null, 'HOT', 'FOLLOW_UP', 'DISQUALIFIED'];
      const next = order[(order.indexOf(row.status || null) + 1) % order.length];
      store.updateRow(id, { status: next || 'NONE' });
    } else if (name === 'visit') {
      store.toggleVisited(id);
    } else if (name === 'link') {
      store.updateRow(id, { visited: true });   // opening a link counts as visiting
    } else if (name === 'sort') {
      store.cycleSort(act.closest('.h-cell').dataset.col);
    } else if (name === 'del-col') {
      container.dispatchEvent(new CustomEvent('delete-column', { detail: act.closest('.h-cell').dataset.col }));
    }
  });

  container.addEventListener('dblclick', (e) => {
    const handle = e.target.closest('.h-resize');
    if (handle) {
      autoFit(handle.closest('.h-cell').dataset.col);
      return;
    }
    const cell = e.target.closest('.c-data');
    const rowEl = e.target.closest('.g-row');
    if (cell && rowEl && !e.target.closest('a')) startEdit(Number(rowEl.dataset.id), cell.dataset.col);
  });

  // column resize by dragging the handle in the header
  container.addEventListener('mousedown', (e) => {
    const handle = e.target.closest('.h-resize');
    if (!handle) return;
    e.preventDefault();
    const col = handle.closest('.h-cell').dataset.col;
    const startX = e.clientX;
    const startW = store.colWidth(col);
    store.state.dragging = true;
    handle.classList.add('dragging');
    const move = (ev) => store.setWidth(col, Math.max(70, startW + ev.clientX - startX), { persist: false });
    const up = () => {
      document.removeEventListener('mousemove', move);
      document.removeEventListener('mouseup', up);
      store.state.dragging = false;
      store.persistSettings();
    };
    document.addEventListener('mousemove', move);
    document.addEventListener('mouseup', up);
  });

  function autoFit(col) {
    const sample = store.state.view.slice(0, 300);
    const longest = sample.reduce((m, r) => Math.max(m, String(r.data[col] ?? '').length), col.length + 3);
    store.setWidth(col, Math.min(520, Math.max(80, longest * 7.4 + 28)));
  }

  container.addEventListener('keydown', (e) => {
    if (editing || e.target.closest('input, textarea, select') || e.ctrlKey && e.key.toLowerCase() !== 'z' || e.altKey) return;
    const { state } = store;
    const key = e.key;
    const handled = () => e.preventDefault();
    if (key === 'ArrowDown') { handled(); store.moveActive(1); }
    else if (key === 'ArrowUp') { handled(); store.moveActive(-1); }
    else if (key === 'PageDown') { handled(); store.moveActive(10); }
    else if (key === 'PageUp') { handled(); store.moveActive(-10); }
    else if (key === 'ArrowRight') { handled(); store.moveCol(1); }
    else if (key === 'ArrowLeft') { handled(); store.moveCol(-1); }
    else if ((key === 'Enter' || key === 'F2') && state.activeId) { handled(); startEdit(state.activeId, state.activeCol); }
    else if (key === '1') store.setStatus('HOT');
    else if (key === '2') store.setStatus('FOLLOW_UP');
    else if (key === '3') store.setStatus('DISQUALIFIED');
    else if (key === '0') store.setStatus('NONE');
    else if (key.toLowerCase() === 'v' && state.activeId) store.toggleVisited(state.activeId);
    else if (key.toLowerCase() === 'o' && state.activeId) {
      const url = normalizeUrl(store.activeRow()?.data[state.activeCol]);
      if (url) { window.open(url, '_blank', 'noopener,noreferrer'); store.updateRow(state.activeId, { visited: true }); }
    } else if (key.toLowerCase() === 'd') container.dispatchEvent(new CustomEvent('toggle-drawer'));
    else if (key.toLowerCase() === 'z' && e.ctrlKey) { handled(); store.undoLast(); }
  });

  store.onChange(() => {
    if (editing) { dirtyWhileEditing = true; return; }
    render();
  });
  store.bus.on('reveal', (i) => { if (i >= 0) scrollToIndex(i); });
  window.addEventListener('resize', schedule);
  render();

  return { render, startEdit, scrollToIndex, destroy: () => window.removeEventListener('resize', schedule) };
}
