import { escapeHtml } from '../utils/format.js';
import { safeUrl } from '../utils/url.js';

export function createGrid(container, store) {
  // simple full-table render before switching to virtual scrolling
  function render() {
    const { file, rows, view, activeId } = store.state;
    if (!file) return;
    const cols = file.columns || [];
    if (!view.length) {
      container.innerHTML = `<div class="grid-empty">No leads match the current filters.</div>`;
      return;
    }
    const head = cols.map((c) => `<th>${escapeHtml(c)}</th>`).join('');
    const body = view.slice(0, 200).map((id) => {
      const r = rows.get(id);
      const cells = cols.map((c) => {
        const val = r.data?.[c] ?? '';
        const href = safeUrl(val);
        return `<td>${href ? `<a href="${escapeHtml(href)}" target="_blank" rel="noopener noreferrer">${escapeHtml(val)}</a>` : escapeHtml(val)}</td>`;
      }).join('');
      return `<tr data-id="${id}" class="${id === activeId ? 'active' : ''}"><td>${r.status}</td>${cells}</tr>`;
    }).join('');

    container.innerHTML = `
      <div class="grid-scroll">
        <table class="simple-grid">
          <thead><tr><th>Status</th>${head}</tr></thead>
          <tbody>${body}</tbody>
        </table>
      </div>`;

    container.querySelectorAll('tbody tr').forEach((tr) => {
      tr.addEventListener('click', () => {
        store.state.activeId = Number(tr.dataset.id);
        render();
      });
    });
  }

  const unsub = store.onChange(render);
  render();
  return { destroy: unsub };
}
