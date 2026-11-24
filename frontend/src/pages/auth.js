import { authApi } from '../api/authApi.js';
import { saveSession } from '../state/session.js';
import { escapeHtml } from '../utils/format.js';

export function render(container, { mode }) {
  const isRegister = mode === 'register';
  container.innerHTML = `
    <div class="page">
      <section class="card auth-card" aria-labelledby="auth-title">
        <h1 id="auth-title">${isRegister ? 'Create your account' : 'Welcome back'}</h1>
        <p class="muted">${isRegister ? 'Work on lead lists together with your team.' : 'Log in to open your workspaces.'}</p>
        <div id="auth-error" class="form-error" role="alert" hidden></div>
        <form id="auth-form" novalidate>
          ${isRegister ? `<div class="field"><label for="name">Name</label><input id="name" type="text" autocomplete="name" maxlength="80" required></div>` : ''}
          <div class="field"><label for="email">Email</label><input id="email" type="email" autocomplete="email" required></div>
          <div class="field"><label for="password">Password ${isRegister ? '<span class="muted">(min 8 characters)</span>' : ''}</label>
            <input id="password" type="password" autocomplete="${isRegister ? 'new-password' : 'current-password'}" minlength="8" required></div>
          <button class="btn primary" type="submit" style="width:100%">${isRegister ? 'Register' : 'Log in'}</button>
        </form>
        <p class="small muted" style="margin-top:16px">
          ${isRegister ? 'Already have an account? <a href="#/login">Log in</a>' : 'New here? <a href="#/register">Create an account</a>'}
        </p>
      </section>
    </div>`;

  const form = container.querySelector('#auth-form');
  const errorBox = container.querySelector('#auth-error');
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    errorBox.hidden = true;
    const email = form.email.value.trim();
    const password = form.password.value;
    if (!email || !password || (isRegister && !form.name.value.trim())) {
      errorBox.textContent = 'Please fill in every field.';
      errorBox.hidden = false;
      return;
    }
    const button = form.querySelector('button[type=submit]');
    button.disabled = true;
    try {
      const result = isRegister
        ? await authApi.register(form.name.value.trim(), email, password)
        : await authApi.login(email, password);
      saveSession(result);
      location.hash = '#/workspaces';
    } catch (err) {
      errorBox.innerHTML = escapeHtml(err.message);
      errorBox.hidden = false;
      button.disabled = false;
    }
  });
  container.querySelector(isRegister ? '#name' : '#email').focus();
}
