import { fileApi } from '../api/fileApi.js';
import { workspaceApi } from '../api/workspaceApi.js';
import { escapeHtml } from '../utils/format.js';

export async function render(container, { id }) {
  container.innerHTML = `<div class="page"><p>Loading workspace...</p></div>`;
  const ws = await workspaceApi.get(id);
  const files = await fileApi.list(id);
  container.innerHTML = `
    <div class="page">
      <div class="row">
        <h1>${escapeHtml(ws.name)}</h1>
        <span class="invite">${escapeHtml(ws.inviteCode)}</span>
      </div>
      <div class="card">
        <h2>CSV Files</h2>
        <input type="file" id="csv-upload" accept=".csv" />
        <ul class="list" id="file-list">
          ${files.map((f) => `<li><a href="#/files/${f.id}">${escapeHtml(f.fileName)}</a></li>`).join('') || '<li>No files yet</li>'}
        </ul>
      </div>
      <div class="card">
        <h2>Members</h2>
        <ul class="list">
          ${ws.members.map((m) => `<li>${escapeHtml(m.name)} (${escapeHtml(m.role)})</li>`).join('')}
        </ul>
      </div>
    </div>`;

  container.querySelector('#csv-upload').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    await fileApi.upload(id, file);
    render(container, { id });
  });
}
