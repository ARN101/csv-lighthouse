import { escapeHtml } from '../utils/format.js';
import { icon } from './icons.js';

export function toast(message, type = 'info', ms = 4500) {
  const host = document.getElementById('toasts');
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.setAttribute('role', type === 'error' ? 'alert' : 'status');
  el.textContent = message;
  host.appendChild(el);
  setTimeout(() => el.remove(), ms);
  return el;
}

/** Opens a native <dialog> (focus trap + Esc come for free). Returns { el, body, close }. */
export function openModal({ title, bodyHtml = '', footerHtml = '', onClose }) {
  const dlg = document.createElement('dialog');
  dlg.innerHTML = `
    <div class="dialog-head"><h2>${escapeHtml(title)}</h2>
      <button class="btn ghost icon-only" data-close aria-label="Close">${icon('x')}</button></div>
    <div class="dialog-body">${bodyHtml}</div>
    ${footerHtml ? `<div class="dialog-foot">${footerHtml}</div>` : ''}`;
  document.body.appendChild(dlg);
  const close = () => {
    if (dlg.open) dlg.close();
  };
  dlg.addEventListener('close', () => {
    dlg.remove();
    onClose?.();
  });
  dlg.addEventListener('click', (e) => {
    if (e.target === dlg || e.target.closest('[data-close]')) close();
  });
  dlg.showModal();
  return { el: dlg, body: dlg.querySelector('.dialog-body'), close };
}

export function confirmDialog(message, confirmLabel = 'Confirm', danger = false) {
  return new Promise((resolve) => {
    let answer = false;
    const m = openModal({
      title: 'Please confirm',
      bodyHtml: `<p>${escapeHtml(message)}</p>`,
      footerHtml: `<button class="btn" data-close>Cancel</button><button class="btn ${danger ? 'danger' : 'primary'}" data-ok>${escapeHtml(confirmLabel)}</button>`,
      onClose: () => resolve(answer),
    });
    m.el.querySelector('[data-ok]').addEventListener('click', () => {
      answer = true;
      m.close();
    });
  });
}

export function promptDialog(title, label, value = '') {
  return new Promise((resolve) => {
    let answer = null;
    const m = openModal({
      title,
      bodyHtml: `<form data-form><div class="field"><label for="prompt-input">${escapeHtml(label)}</label>
        <input id="prompt-input" type="text" value="${escapeHtml(value)}" maxlength="100" required /></div></form>`,
      footerHtml: `<button class="btn" data-close>Cancel</button><button class="btn primary" data-ok>OK</button>`,
      onClose: () => resolve(answer),
    });
    const input = m.el.querySelector('input');
    const submit = () => {
      answer = input.value.trim() || null;
      m.close();
    };
    m.el.querySelector('[data-ok]').addEventListener('click', submit);
    m.el.querySelector('[data-form]').addEventListener('submit', (e) => {
      e.preventDefault();
      submit();
    });
    input.select();
  });
}

/** Copies text and shows a small toast. */
export async function copyText(text, what = 'Copied') {
  try {
    await navigator.clipboard.writeText(text);
    toast(`${what} to clipboard`);
  } catch {
    toast('Copy failed. Select the text and press Ctrl+C.', 'warn');
  }
}

export function setTheme(theme) {
  document.documentElement.dataset.theme = theme;
  localStorage.setItem('csvl.theme', theme);
}

export function initTheme() {
  const saved = localStorage.getItem('csvl.theme');
  const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)').matches;
  document.documentElement.dataset.theme = saved || (prefersDark ? 'dark' : 'light');
}
