import { activityApi } from '../api/activityApi.js';
import { fileApi } from '../api/fileApi.js';
import { workspaceApi } from '../api/workspaceApi.js';
import { getUser } from '../state/session.js';
import { confirmDialog, copyText, promptDialog, toast } from '../ui/dom.js';
import { icon } from '../ui/icons.js';
import { escapeHtml, formatDateTime, timeAgo } from '../utils/format.js';

const ACTION_TEXT = {
  FILE_UPLOADED: 'uploaded', FILE_DELETED: 'deleted a file', DUPLICATES_PURGED: 'removed duplicates', TRACKING_STRIPPED: 'cleaned tracking links',
  DOMAIN_EXTRACTED: 'extracted domains', FIND_REPLACE: 'ran find & replace', ROW_STATUS_CHANGED: 'changed lead status', ROWS_DELETED: 'deleted rows',
  COLUMN_DELETED: 'deleted a column', MEMBER_JOINED: 'joined', MEMBER_LEFT: 'left', MEMBER_REMOVED: 'removed a member',
};

export async function render(container, { id }) {
  const me = getUser();
  container.innerHTML = `<div class="page"><p class="muted">Loading...</p></div>`;
  let ws;
  try {
    ws = await workspaceApi.get(id);
  } catch (e) {
    container.innerHTML = `<div class="page"><div class="form-error">${escapeHtml(e.message)}</div><a href="#/workspaces">Back to workspaces</a></div>`;
    return;
  }
  const isOwner = ws.role === 'OWNER';

  container.innerHTML = `
    <div class="page">
      <div class="page-head">
        <div><p class="small muted" style="margin:0"><a href="#/workspaces">Workspaces</a> / </p><h1>${escapeHtml(ws.name)}</h1></div>
        <div class="row">
          <span class="muted small">Invite code</span>
          <span class="invite" id="invite">${escapeHtml(ws.inviteCode)}</span>
          <button class="btn small" id="copy-code">${icon('copy')} Copy</button>
          ${isOwner ? `<button class="btn small" id="new-code">${icon('refresh')} New code</button>` : ''}
        </div>
      </div>
      <div class="two-col">
        <div class="stack">
          <section class="card" aria-labelledby="files-h">
            <h2 id="files-h">Lead files</h2>
            <div class="dropzone" id="dropzone" tabindex="0" role="button" aria-label="Upload a CSV file">
              ${icon('upload', '24px')}<p style="margin:8px 0 0"><strong>Drop a CSV here</strong> or click to choose (max 10 MB, 50,000 rows)</p>
              <input type="file" id="file-input" accept=".csv,text/csv" hidden>
            </div>
            <ul class="list" id="file-list" style="margin-top:12px"></ul>
          </section>
          <section class="card" aria-labelledby="feed-h">
            <h2 id="feed-h">Activity</h2>
            <ul class="list feed" id="feed"><li class="muted">Loading...</li></ul>
          </section>
        </div>
        <section class="card" aria-labelledby="members-h">
          <h2 id="members-h">Members</h2>
          <ul class="list" id="members"></ul>
        </section>
      </div>
    </div>`;

  const fileList = container.querySelector('#file-list');
  const feed = container.querySelector('#feed');
  const membersEl = container.querySelector('#members');

  function renderMembers() {
    membersEl.innerHTML = ws.members.map((m) => {
      const you = m.userId === me?.id;
      const canRemove = !you && isOwner && m.role !== 'OWNER';
      const canLeave = you && m.role !== 'OWNER';
      return `<li><div class="grow"><div class="title">${escapeHtml(m.name)}${you ? ' (you)' : ''}</div><div class="small muted">${escapeHtml(m.email)}</div></div>
        <span class="badge ${m.role === 'OWNER' ? 'owner' : ''}">${m.role === 'OWNER' ? 'Owner' : 'Member'}</span>
        ${canRemove ? `<button class="btn small danger" data-remove="${m.userId}">Remove</button>` : ''}
        ${canLeave ? `<button class="btn small danger" data-leave="${m.userId}">Leave</button>` : ''}</li>`;
    }).join('');
  }

  async function loadFiles() {
    try {
      const files = await fileApi.list(id);
      fileList.innerHTML = files.length
        ? files.map((f) => `<li>
            <div class="grow"><a class="title" href="#/files/${f.id}">${icon('file')} ${escapeHtml(f.fileName)}</a>
              <div class="small muted">${f.rowCount.toLocaleString()} rows · ${escapeHtml(f.uploadedByName)} · ${formatDateTime(f.uploadedAt)}</div></div>
            <a class="btn small" href="#/files/${f.id}">Open</a>
            <button class="btn small ghost icon-only" data-rename="${f.id}" data-name="${escapeHtml(f.fileName)}" aria-label="Rename ${escapeHtml(f.fileName)}">${icon('edit')}</button>
            <button class="btn small ghost icon-only" data-delete="${f.id}" data-name="${escapeHtml(f.fileName)}" aria-label="Delete ${escapeHtml(f.fileName)}">${icon('trash')}</button></li>`).join('')
        : `<li class="muted">No files yet. Upload your first lead list.</li>`;
    } catch (e) {
      fileList.innerHTML = `<li class="form-error">${escapeHtml(e.message)}</li>`;
    }
  }

  async function loadFeed() {
    try {
      const items = await activityApi.feed(id, 0, 15);
      feed.innerHTML = items.length
        ? items.map((a) => `<li><span class="who">${escapeHtml(a.userName)}</span> ${escapeHtml(ACTION_TEXT[a.action] || a.action.toLowerCase())}
            ${a.details ? `<span class="muted">· ${escapeHtml(a.details)}</span>` : ''}
            <div class="small muted">${timeAgo(a.createdAt)}</div></li>`).join('')
        : `<li class="muted">Nothing happened yet.</li>`;
    } catch {
      /* the feed is optional, ignore errors */
    }
  }

  async function reloadWorkspace() {
    ws = await workspaceApi.get(id);
    renderMembers();
  }

  // upload
  const dropzone = container.querySelector('#dropzone');
  const input = container.querySelector('#file-input');
  async function upload(file) {
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.csv')) {
      toast('Please choose a .csv file', 'error');
      return;
    }
    dropzone.setAttribute('aria-busy', 'true');
    toast(`Uploading ${file.name}...`);
    try {
      await fileApi.upload(id, file);
      toast('Upload finished');
      await Promise.all([loadFiles(), loadFeed()]);
    } catch (e) {
      toast(e.message, 'error');
    } finally {
      dropzone.removeAttribute('aria-busy');
      input.value = '';
    }
  }
  dropzone.addEventListener('click', () => input.click());
  dropzone.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      input.click();
    }
  });
  input.addEventListener('change', () => upload(input.files[0]));
  dropzone.addEventListener('dragover', (e) => { e.preventDefault(); dropzone.classList.add('over'); });
  dropzone.addEventListener('dragleave', () => dropzone.classList.remove('over'));
  dropzone.addEventListener('drop', (e) => {
    e.preventDefault();
    dropzone.classList.remove('over');
    upload(e.dataTransfer.files[0]);
  });

  // file actions
  fileList.addEventListener('click', async (e) => {
    const del = e.target.closest('[data-delete]');
    const ren = e.target.closest('[data-rename]');
    try {
      if (del && await confirmDialog(`Delete "${del.dataset.name}" and all its rows for everyone?`, 'Delete', true)) {
        await fileApi.remove(del.dataset.delete);
        toast('File deleted');
        await Promise.all([loadFiles(), loadFeed()]);
      } else if (ren) {
        const name = await promptDialog('Rename file', 'File name', ren.dataset.name);
        if (name) {
          await fileApi.update(ren.dataset.rename, { fileName: name });
          await loadFiles();
        }
      }
    } catch (err) {
      toast(err.message, 'error');
    }
  });

  // members + invite code
  container.querySelector('#copy-code').onclick = () => copyText(ws.inviteCode, 'Invite code copied');
  const newCode = container.querySelector('#new-code');
  if (newCode) {
    newCode.onclick = async () => {
      try {
        ws = await workspaceApi.newInviteCode(id);
        container.querySelector('#invite').textContent = ws.inviteCode;
        toast('New invite code created. The old one no longer works.');
      } catch (e) {
        toast(e.message, 'error');
      }
    };
  }
  membersEl.addEventListener('click', async (e) => {
    const remove = e.target.closest('[data-remove]');
    const leave = e.target.closest('[data-leave]');
    try {
      if (remove && await confirmDialog('Remove this member from the workspace?', 'Remove', true)) {
        await workspaceApi.removeMember(id, remove.dataset.remove);
        await reloadWorkspace();
      } else if (leave && await confirmDialog('Leave this workspace?', 'Leave', true)) {
        await workspaceApi.removeMember(id, leave.dataset.leave);
        location.hash = '#/workspaces';
      }
    } catch (err) {
      toast(err.message, 'error');
    }
  });

  renderMembers();
  await Promise.all([loadFiles(), loadFeed()]);
  const timer = setInterval(() => { if (!document.hidden) loadFeed(); }, 10000);
  return () => clearInterval(timer);
}
