import { copyText } from '../ui/dom.js';
import { icon, STATUS_ICONS } from '../ui/icons.js';
import { escapeHtml, formatDateTime, STATUS_LABELS } from '../utils/format.js';
import { isUrlString, normalizeUrl } from '../utils/url.js';

/** Lead detail drawer: edit every field of the active lead, set status, jump to previous / next lead. */
export function createDrawer(aside, store) {
  let lastId = null;

  const isOpen = () => !aside.hidden;

  function render() {
    if (!isOpen()) return;
    const row = store.activeRow();
    // do not rebuild while the user is typing in the drawer (a poll would wipe the text)
    if (aside.contains(document.activeElement) && row && row.id === lastId && document.activeElement.matches('input, textarea')) return;
    lastId = row?.id ?? null;
    if (!row) {
      aside.innerHTML = `<div class="drawer-head"><h2>Lead details</h2><button class="btn ghost icon-only" data-act="close" aria-label="Close drawer">${icon('x')}</button></div>
        <div class="drawer-body"><p class="muted">Select a row to see its details.</p></div>`;
      return;
    }
    const index = store.viewIndexOf(row.id);
    const title = row.data[store.state.columns[0]] || `Row ${index + 1}`;
    const fields = store.state.columns.map((c) => {
      const v = row.data[c] ?? '';
      const open = isUrlString(v) ? `<a class="btn small icon-only" href="${escapeHtml(normalizeUrl(v))}" target="_blank" rel="noopener noreferrer" data-act="open" aria-label="Open ${escapeHtml(c)} link">${icon('external')}</a>` : '';
      return `<div class="drawer-field"><label for="df-${escapeHtml(c)}">${escapeHtml(c)}</label>
        <div class="row"><input id="df-${escapeHtml(c)}" type="text" data-col="${escapeHtml(c)}" value="${escapeHtml(v)}">
          ${open}<button class="btn small icon-only" data-act="copy" data-value="${escapeHtml(v)}" aria-label="Copy ${escapeHtml(c)}">${icon('copy')}</button></div></div>`;
    }).join('');
    const statusButtons = Object.entries(STATUS_LABELS).map(([key, label]) =>
      `<button class="btn small" data-act="status" data-status="${key}" aria-pressed="${row.status === key}">${icon(STATUS_ICONS[key])} ${label}</button>`).join('');
    aside.innerHTML = `
      <div class="drawer-head">
        <button class="btn ghost icon-only" data-act="prev" aria-label="Previous lead" ${index <= 0 ? 'disabled' : ''}>${icon('left')}</button>
        <h2 title="${escapeHtml(title)}">${escapeHtml(title)}</h2>
        <button class="btn ghost icon-only" data-act="next" aria-label="Next lead" ${index >= store.state.view.length - 1 ? 'disabled' : ''}>${icon('right')}</button>
        <button class="btn ghost icon-only" data-act="close" aria-label="Close drawer">${icon('x')}</button>
      </div>
      <div class="drawer-body">
        <div class="drawer-field"><span class="small" style="font-weight:600">Status</span>
          <div class="row" style="margin-top:4px">${statusButtons}</div></div>
        <div class="drawer-field"><button class="btn small" data-act="visit" aria-pressed="${row.visited}">${icon(row.visited ? 'check' : 'eye')} ${row.visited ? 'Visited' : 'Mark as visited'}</button></div>
        ${fields}
      </div>
      <div class="drawer-foot">${row.updatedByName ? `Last edited by <strong>${escapeHtml(row.updatedByName)}</strong> · ${formatDateTime(row.updatedAt)}` : 'Not edited yet'}</div>`;
  }

  aside.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-act]');
    const row = store.activeRow();
    if (!btn) return;
    const act = btn.dataset.act;
    if (act === 'close') close();
    else if (act === 'prev') store.moveActive(-1);
    else if (act === 'next') store.moveActive(1);
    else if (act === 'copy') copyText(btn.dataset.value, 'Copied');
    else if (act === 'status' && row) store.setStatus(btn.dataset.status, [row.id]);
    else if (act === 'visit' && row) store.toggleVisited(row.id);
    else if (act === 'open' && row) store.updateRow(row.id, { visited: true });
  });

  aside.addEventListener('change', (e) => {
    const input = e.target.closest('input[data-col]');
    const row = store.activeRow();
    if (!input || !row) return;
    if ((row.data[input.dataset.col] ?? '') !== input.value) store.updateRow(row.id, { data: { [input.dataset.col]: input.value } });
  });

  aside.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') close();
    if (e.key === 'Enter' && e.target.matches('input')) e.target.blur();
  });

  function open() {
    aside.hidden = false;
    lastId = null;
    render();
  }

  function close() {
    aside.hidden = true;
    document.querySelector('.grid-scroll')?.focus();
  }

  store.onChange(render);
  return { open, close, toggle: () => (isOpen() ? close() : open()), isOpen };
}
