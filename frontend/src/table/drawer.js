import { escapeHtml } from '../utils/format.js';

export function createDrawer(container, store) {
  let open = false;
  function render() {
    if (!open || !store.state.activeId) {
      container.hidden = true;
      return;
    }
    const row = store.state.rows.get(store.state.activeId);
    if (!row) return;
    container.hidden = false;
    const fields = (store.state.file.columns || []).map((c) => `
      <div class="drawer-field">
        <label>${escapeHtml(c)}</label>
        <input type="text" data-col="${escapeHtml(c)}" value="${escapeHtml(row.data?.[c] || '')}" />
      </div>`).join('');
    container.innerHTML = `
      <div class="drawer-head">
        <h2>Lead #${row.id}</h2>
        <button class="btn ghost" id="drawer-close">Close</button>
      </div>
      <div class="drawer-body">${fields}</div>`;
    container.querySelector('#drawer-close').onclick = () => {
      open = false;
      render();
    };
  }
  const unsub = store.onChange(render);
  return {
    isOpen: () => open,
    toggle() { open = !open; render(); },
    destroy: unsub,
  };
}
