import { fileApi } from '../api/fileApi.js';
import { confirmDialog, openModal, toast } from '../ui/dom.js';
import { escapeHtml } from '../utils/format.js';

const TABS = [
  ['dupes', 'Duplicates'],
  ['tracking', 'Tracking links'],
  ['domain', 'Extract domain'],
  ['replace', 'Find & replace'],
];

/** Data cleaning dialog. All work runs on the server; afterwards we reload the rows. */
export function openCleanModal(store, fileId) {
  const cols = store.state.columns;
  const colOptions = (selected) => cols.map((c) => `<option value="${escapeHtml(c)}" ${c === selected ? 'selected' : ''}>${escapeHtml(c)}</option>`).join('');
  const m = openModal({
    title: 'Clean data',
    bodyHtml: `
      <div class="tabs" role="tablist">${TABS.map(([id, label], i) =>
        `<button role="tab" id="tab-${id}" aria-selected="${i === 0}" aria-controls="pane-${id}" data-tab="${id}">${label}</button>`).join('')}</div>
      <section id="pane-dupes" role="tabpanel" aria-labelledby="tab-dupes">
        <p class="muted small">Finds leads that appear more than once. Purging keeps the first one and removes the rest for everyone.</p>
        <div class="field"><label for="dupe-key">Match by</label>
          <select id="dupe-key"><option value="DOMAIN">Website domain</option><option value="COMPANY">Company name</option><option value="EMAIL">Email address</option></select></div>
        <div class="row"><button class="btn" id="dupe-scan">Scan</button><button class="btn danger" id="dupe-purge">Remove duplicates</button></div>
        <div id="dupe-result" class="small" style="margin-top:12px" aria-live="polite"></div>
      </section>
      <section id="pane-tracking" role="tabpanel" aria-labelledby="tab-tracking" hidden>
        <p class="muted small">Removes utm_* and click-id parameters (fbclid, gclid ...) from every web link in the file.</p>
        <button class="btn primary" id="track-go">Clean links</button>
      </section>
      <section id="pane-domain" role="tabpanel" aria-labelledby="tab-domain" hidden>
        <p class="muted small">Writes the domain of a link column (like example.com) into a new column.</p>
        <div class="field"><label for="dom-src">Source column</label><select id="dom-src">${colOptions(store.websiteColumn() || cols[0])}</select></div>
        <div class="field"><label for="dom-target">New column name</label><input id="dom-target" type="text" value="Clean Domain" maxlength="100"></div>
        <button class="btn primary" id="dom-go">Extract domains</button>
      </section>
      <section id="pane-replace" role="tabpanel" aria-labelledby="tab-replace" hidden>
        <div class="field"><label for="fr-find">Find</label><input id="fr-find" type="text"></div>
        <div class="field"><label for="fr-replace">Replace with</label><input id="fr-replace" type="text"></div>
        <div class="field"><label for="fr-col">In column</label><select id="fr-col"><option value="">All columns</option>${colOptions()}</select></div>
        <div class="check field"><input id="fr-case" type="checkbox"><label for="fr-case">Match case</label></div>
        <button class="btn primary" id="fr-go">Replace all</button>
      </section>`,
    footerHtml: '<button class="btn" data-close>Close</button>',
  });
  const $ = (sel) => m.el.querySelector(sel);

  m.el.querySelectorAll('[data-tab]').forEach((tab) => tab.addEventListener('click', () => {
    m.el.querySelectorAll('[data-tab]').forEach((t) => t.setAttribute('aria-selected', String(t === tab)));
    TABS.forEach(([id]) => { $(`#pane-${id}`).hidden = id !== tab.dataset.tab; });
  }));

  async function run(button, task, done) {
    button.disabled = true;
    try {
      const res = await task();
      await store.reloadRows();
      toast(done(res));
    } catch (e) {
      toast(e.message, 'error');
    } finally {
      button.disabled = false;
    }
  }

  $('#dupe-scan').addEventListener('click', async () => {
    const out = $('#dupe-result');
    try {
      const scan = await fileApi.scanDuplicates(fileId, $('#dupe-key').value);
      out.innerHTML = scan.groups.length
        ? `<strong>${scan.groups.length}</strong> groups, <strong>${scan.removable}</strong> rows would be removed.<ul>${scan.groups.slice(0, 8).map((g) =>
          `<li>${escapeHtml(g.key)} (${g.rowIds.length} rows)</li>`).join('')}</ul>${scan.groups.length > 8 ? '<span class="muted">and more...</span>' : ''}`
        : 'No duplicates found.';
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#dupe-purge').addEventListener('click', async (e) => {
    if (!(await confirmDialog('Remove duplicate leads for everyone? The first lead of each group is kept.', 'Remove', true))) return;
    await run(e.target, () => fileApi.purgeDuplicates(fileId, $('#dupe-key').value), (r) => `Removed ${r.affected} duplicate rows`);
    $('#dupe-result').textContent = '';
  });
  $('#track-go').addEventListener('click', (e) => run(e.target, () => fileApi.stripTracking(fileId), (r) => `Cleaned links in ${r.affected} rows`));
  $('#dom-go').addEventListener('click', (e) => run(e.target,
    () => fileApi.extractDomain(fileId, $('#dom-src').value, $('#dom-target').value.trim()),
    (r) => `Domain filled for ${r.affected} rows`));
  $('#fr-go').addEventListener('click', (e) => {
    const find = $('#fr-find').value;
    if (!find) { toast('Type the text to find', 'warn'); return; }
    run(e.target, () => fileApi.findReplace(fileId, {
      find, replace: $('#fr-replace').value, column: $('#fr-col').value || null, caseSensitive: $('#fr-case').checked,
    }), (r) => `Changed ${r.affected} rows`);
  });
}
