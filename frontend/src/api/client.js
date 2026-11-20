import { clearSession, getToken } from '../state/session.js';

const BASE = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '');

export class ApiError extends Error {
  constructor(status, message, body) {
    super(message);
    this.status = status;
    this.body = body;
  }
}

/** Adapter pattern: the rest of the app never calls fetch directly. */
async function send(path, { method = 'GET', body, form } = {}) {
  const headers = {};
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (form) {
    payload = form;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  let res;
  try {
    res = await fetch(`${BASE}${path}`, { method, headers, body: payload });
  } catch {
    throw new ApiError(0, 'Cannot reach the server. Check your connection.', null);
  }
  if (res.status === 401 && token && !path.startsWith('/api/auth/login')) {
    clearSession();
    location.hash = '#/login';
  }
  return res;
}

async function failure(res) {
  let data = null;
  try {
    data = await res.json();
  } catch {
    // body is not JSON
  }
  return new ApiError(res.status, data?.message || `Request failed (${res.status})`, data);
}

export async function request(path, options) {
  const res = await send(path, options);
  if (!res.ok) throw await failure(res);
  if (res.status === 204) return null;
  return res.json();
}

/** Used for CSV downloads. Returns { blob, filename }. */
export async function requestBlob(path) {
  const res = await send(path);
  if (!res.ok) throw await failure(res);
  const disposition = res.headers.get('Content-Disposition') || '';
  const match = /filename\*=UTF-8''([^;]+)/i.exec(disposition) || /filename="?([^";]+)"?/i.exec(disposition);
  return { blob: await res.blob(), filename: match ? decodeURIComponent(match[1]) : 'export.csv' };
}
