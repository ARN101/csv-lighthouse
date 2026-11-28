import { openModal, toast } from '../ui/dom.js';
import { escapeHtml } from '../utils/format.js';
import { isUrlString, normalizeUrl } from '../utils/url.js';

/** Batch link opener: opens the next N links of a column in new tabs and marks those leads as visited. */
export function openBatchOpener(store) {
  const { state } = store;
  const sample = state.view.slice(0, 200);
  const urlColumns = state.columns.filter((c) => sample.some((r) => isUrlString(r.data[c])));
  if (!urlColumns.length) {
    toast('No column with web links found in this view', 'warn');
    return;
  }
  const preferred = store.websiteColumn();
  const options = urlColumns.map((c) => `<option value="${escapeHtml(c)}" ${c === preferred ? 'selected' : ''}>${escapeHtml(c)}</option>`).join('');
  const m = openModal({
    title: 'Batch open links',
    bodyHtml: `
      <p class="muted small">Opens links in new tabs, starting from the first unvisited lead in the current view, then marks them visited.
        Your browser may ask you to allow pop-ups for this site.</p>
      <div class="field"><label for="bo-col">Link column</label><select id="bo-col">${options}</select></div>
      <div class="field"><label for="bo-count">How many links (1 to 20)</label><input id="bo-count" type="number" min="1" max="20" value="5"></div>
      <div class="check"><input id="bo-active" type="checkbox"><label for="bo-active">Start from the selected row instead</label></div>`,
    footerHtml: '<button class="btn" data-close>Cancel</button><button class="btn primary" id="bo-go">Open links</button>',
  });
  m.el.querySelector('#bo-go').addEventListener('click', () => {
    const col = m.el.querySelector('#bo-col').value;
    const count = Math.min(20, Math.max(1, Number(m.el.querySelector('#bo-count').value) || 5));
    const fromActive = m.el.querySelector('#bo-active').checked;
    let rows = state.view;
    if (fromActive && state.activeId) {
      const i = store.viewIndexOf(state.activeId);
      rows = i >= 0 ? rows.slice(i) : rows;
    } else {
      rows = rows.filter((r) => !r.visited);
    }
    const targets = rows.filter((r) => isUrlString(r.data[col])).slice(0, count);
    if (!targets.length) {
      toast('No links to open', 'warn');
      return;
    }
    let opened = 0;
    for (const row of targets) {
      const w = window.open(normalizeUrl(row.data[col]), '_blank');
      if (w) { w.opener = null; opened++; }
    }
    if (opened < targets.length) toast(`Only ${opened} of ${targets.length} tabs opened. Allow pop-ups for this site and try again.`, 'warn', 8000);
    else toast(`Opened ${opened} link${opened === 1 ? '' : 's'}`);
    if (opened) store.bulk(targets.slice(0, opened).map((r) => r.id), 'MARK_VISITED');
    m.close();
  });
}
