import { fileApi } from '../api/fileApi.js';
import { openModal, toast } from '../ui/dom.js';
import { downloadBlob, toCsv } from '../utils/csv.js';

const MAX_IDS_IN_URL = 800;

/** Export dialog: the server builds the CSV; very large id lists are built in the browser instead. */
export function openExportModal(store, fileId) {
  const { state } = store;
  const selected = state.selected.size;
  const viewCount = state.view.length;
  const filtered = viewCount !== state.rows.size;
  const m = openModal({
    title: 'Export CSV',
    bodyHtml: `
      <p class="muted small">The file opens in Excel (UTF-8 with BOM). Status and visited columns are added at the end.</p>
      <fieldset style="border:0;padding:0;margin:0"><legend class="sr-only">What to export</legend>
        <div class="check field"><input type="radio" name="mode" id="m-all" value="ALL" checked><label for="m-all">All leads (${state.rows.size.toLocaleString()})</label></div>
        <div class="check field"><input type="radio" name="mode" id="m-unvisited" value="UNVISITED"><label for="m-unvisited">Unvisited leads only</label></div>
        <div class="check field"><input type="radio" name="mode" id="m-view" value="VIEW" ${filtered ? '' : 'disabled'}><label for="m-view">Current view: search, filters and sort (${viewCount.toLocaleString()})</label></div>
        <div class="check field"><input type="radio" name="mode" id="m-selected" value="SELECTED" ${selected ? '' : 'disabled'}><label for="m-selected">Selected rows (${selected})</label></div>
      </fieldset>`,
    footerHtml: '<button class="btn" data-close>Cancel</button><button class="btn primary" id="exp-go">Download</button>',
  });
  m.el.querySelector('#exp-go').addEventListener('click', async (e) => {
    const mode = m.el.querySelector('input[name=mode]:checked').value;
    e.target.disabled = true;
    try {
      const rowsForIds = mode === 'SELECTED' ? state.order.filter((r) => state.selected.has(r.id)) : state.view;
      let result;
      if (mode === 'ALL' || mode === 'UNVISITED') {
        result = await fileApi.exportCsv(fileId, mode);
      } else if (rowsForIds.length <= MAX_IDS_IN_URL) {
        result = await fileApi.exportCsv(fileId, 'SELECTED', { ids: rowsForIds.map((r) => r.id) });
      } else {
        // too many ids for a URL: build the CSV here (same format as the server)
        const cols = [...state.columns, 'Lead Status', 'Visited'];
        const rows = rowsForIds.map((r) => ({ ...r.data, 'Lead Status': r.status || '', Visited: r.visited ? 'Yes' : 'No' }));
        result = { blob: new Blob([toCsv(cols, rows)], { type: 'text/csv;charset=utf-8' }), filename: `${state.file.fileName.replace(/\.csv$/i, '')}-${mode.toLowerCase()}.csv` };
      }
      downloadBlob(result.blob, result.filename);
      m.close();
    } catch (err) {
      toast(err.message, 'error');
      e.target.disabled = false;
    }
  });
}
