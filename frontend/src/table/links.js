import { openModal, toast } from '../ui/dom.js';
import { escapeHtml } from '../utils/format.js';
import { openUrlsInTabs } from '../utils/openLinks.js';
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
    const urls = targets.map((r) => normalizeUrl(r.data[col]));
    const { opened, blocked } = openUrlsInTabs(urls);
    if (opened.length) store.bulk(opened.map((i) => targets[i].id), 'MARK_VISITED');
    if (!blocked.length) {
      toast(`Opened ${opened.length} link${opened.length === 1 ? '' : 's'}`);
      m.close();
      return;
    }
    showBlockedFallback(m, store, blocked.map((i) => ({ id: targets[i].id, url: urls[i] })), opened.length, targets.length);
  });
}

/**
 * Browsers allow one pop-up per click, so the rest were blocked. Instead of failing, keep the dialog open:
 * list the remaining links (each normal click opens a tab and marks the lead visited) and offer a retry
 * that opens them all at once after the user allows pop-ups for this site.
 */
function showBlockedFallback(m, store, pending, openedCount, total) {
  const remaining = new Map(pending.map((p) => [String(p.id), p]));
  const items = pending.map((p) => `<li data-key="${escapeHtml(String(p.id))}"><a href="${escapeHtml(p.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(p.url)}</a></li>`).join('');
  m.body.innerHTML = `
    <p><strong>${openedCount} of ${total}</strong> tabs opened. Your browser blocked the rest because it allows only one pop-up per click.</p>
    <p class="muted small">To open them all at once, allow pop-ups for this site (click the blocked pop-up icon in the address bar), then press
      <em>Open remaining</em>. Or click the links below; each one opens a tab and marks that lead visited.</p>
    <ul class="blocked-links">${items}</ul>`;
  const foot = m.el.querySelector('.dialog-foot');
  foot.innerHTML = '<button class="btn" data-close>Done</button><button class="btn primary" id="bo-retry">Open remaining</button>';

  /** Marks the given leads visited, greys their links out, and closes the dialog when nothing is left. */
  const markDone = (keys) => {
    const ids = keys.filter((k) => remaining.has(k)).map((k) => remaining.get(k).id);
    if (!ids.length) return;
    keys.forEach((k) => {
      remaining.delete(k);
      m.body.querySelector(`li[data-key="${CSS.escape(k)}"]`)?.classList.add('visited');
    });
    store.bulk(ids, 'MARK_VISITED');
    if (!remaining.size) {
      toast('All links opened');
      m.close();
    }
  };

  m.body.addEventListener('click', (e) => {
    const li = e.target.closest('a') && e.target.closest('li[data-key]');
    if (li) markDone([li.dataset.key]); // the browser opens the tab itself; we only record it
  });

  foot.querySelector('#bo-retry').addEventListener('click', () => {
    const entries = [...remaining.entries()];
    const { opened, blocked } = openUrlsInTabs(entries.map(([, p]) => p.url));
    markDone(opened.map((i) => entries[i][0]));
    if (blocked.length) toast('Still blocked. Allow pop-ups for this site, or click the links one by one.', 'warn', 8000);
  });
}
