import './styles/tokens.css';
import './styles/base.css';
import './styles/components.css';
import { getUser, clearSession, isLoggedIn } from './state/session.js';
import { icon } from './ui/icons.js';
import { initTheme, setTheme } from './ui/dom.js';
import { escapeHtml } from './utils/format.js';

import * as authPage from './pages/auth.js';
import * as workspacesPage from './pages/workspaces.js';
import * as workspacePage from './pages/workspace-detail.js';
import * as editorPage from './pages/file-editor.js';

// tiny hash router: pattern -> page module
const routes = [
  { pattern: /^\/login$/, page: authPage, params: () => ({ mode: 'login' }), public: true },
  { pattern: /^\/register$/, page: authPage, params: () => ({ mode: 'register' }), public: true },
  { pattern: /^\/workspaces$/, page: workspacesPage, params: () => ({}) },
  { pattern: /^\/workspaces\/(\d+)$/, page: workspacePage, params: (m) => ({ id: Number(m[1]) }) },
  { pattern: /^\/files\/(\d+)$/, page: editorPage, params: (m) => ({ id: Number(m[1]) }) },
];

const main = document.getElementById('main');
let cleanup = null;

function renderTopbar() {
  const user = getUser();
  const dark = document.documentElement.dataset.theme === 'dark';
  document.getElementById('topbar').innerHTML = `
    <a class="brand" href="#/workspaces"><span class="logo">${icon('logo', '14px')}</span> CSV Lighthouse</a>
    <span class="spacer"></span>
    ${user ? `<span class="who">${escapeHtml(user.name)}</span>` : ''}
    <button class="btn ghost icon-only" id="theme-btn" aria-label="Switch to ${dark ? 'light' : 'dark'} theme">${icon(dark ? 'sun' : 'moon')}</button>
    ${user ? `<button class="btn ghost" id="logout-btn">${icon('logout')} Log out</button>` : ''}`;
  document.getElementById('theme-btn').onclick = () => {
    setTheme(dark ? 'light' : 'dark');
    renderTopbar();
  };
  const logout = document.getElementById('logout-btn');
  if (logout) {
    logout.onclick = () => {
      clearSession();
      location.hash = '#/login';
    };
  }
}

async function route() {
  if (cleanup) {
    cleanup();
    cleanup = null;
  }
  const path = location.hash.replace(/^#/, '') || '/workspaces';
  const match = routes.map((r) => ({ r, m: r.pattern.exec(path) })).find((x) => x.m);
  if (!match) {
    location.hash = '#/workspaces';
    return;
  }
  if (!match.r.public && !isLoggedIn()) {
    location.hash = '#/login';
    return;
  }
  if (match.r.public && isLoggedIn()) {
    location.hash = '#/workspaces';
    return;
  }
  renderTopbar();
  main.innerHTML = '';
  cleanup = (await match.r.page.render(main, match.r.params(match.m))) || null;
  main.focus({ preventScroll: true });
}

initTheme();
window.addEventListener('hashchange', route);
route();
