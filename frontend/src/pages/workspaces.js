import { workspaceApi } from '../api/workspaceApi.js';
import { toast } from '../ui/dom.js';
import { icon } from '../ui/icons.js';
import { escapeHtml } from '../utils/format.js';

export async function render(container) {
  container.innerHTML = `
    <div class="page">
      <div class="page-head"><h1>My workspaces</h1></div>
      <div id="ws-list" class="grid-2" aria-live="polite"><p class="muted">Loading...</p></div>
      <div class="two-col" style="margin-top:24px">
        <form class="card" id="create-form">
          <h2>Create a workspace</h2>
          <div class="field"><label for="ws-name">Workspace name</label><input id="ws-name" type="text" maxlength="80" required placeholder="e.g. Sales Team"></div>
          <button class="btn primary" type="submit">${icon('plus')} Create</button>
        </form>
        <form class="card" id="join-form">
          <h2>Join with a code</h2>
          <div class="field"><label for="ws-code">Invite code</label><input id="ws-code" type="text" maxlength="12" required placeholder="ABCD2345" autocapitalize="characters"></div>
          <button class="btn" type="submit">${icon('users')} Join</button>
        </form>
      </div>
    </div>`;

  const list = container.querySelector('#ws-list');
  async function load() {
    try {
      const items = await workspaceApi.list();
      list.innerHTML = items.length
        ? items.map((w) => `
          <a class="card link" href="#/workspaces/${w.id}">
            <h2>${escapeHtml(w.name)}</h2>
            <div class="row"><span class="badge ${w.role === 'OWNER' ? 'owner' : ''}">${w.role === 'OWNER' ? 'Owner' : 'Member'}</span>
            <span class="muted small">${w.memberCount} member${w.memberCount === 1 ? '' : 's'}</span></div>
          </a>`).join('')
        : `<div class="empty card" style="grid-column:1/-1">You are not in a workspace yet. Create one or join with a code.</div>`;
    } catch (e) {
      list.innerHTML = `<div class="form-error">${escapeHtml(e.message)}</div>`;
    }
  }

  container.querySelector('#create-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      const ws = await workspaceApi.create(e.target['ws-name'].value);
      location.hash = `#/workspaces/${ws.id}`;
    } catch (err) {
      toast(err.message, 'error');
    }
  });
  container.querySelector('#join-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      const ws = await workspaceApi.join(e.target['ws-code'].value);
      toast(`Joined ${ws.name}`);
      location.hash = `#/workspaces/${ws.id}`;
    } catch (err) {
      toast(err.message, 'error');
    }
  });
  await load();
}
