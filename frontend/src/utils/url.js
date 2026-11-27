// Pure helpers for recognising and cleaning cell values. Tested with Vitest.

const URL_RE = /^(https?:\/\/|www\.)\S+$/i;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const TRACKING_EXACT = new Set(['fbclid', 'gclid', 'msclkid', 'dclid', 'yclid', 'igshid', 'mc_cid', 'mc_eid', '_hsenc', '_hsmi', 'mkt_tok', 'ref_src']);

export function isUrlString(value) {
  return typeof value === 'string' && URL_RE.test(value.trim());
}

export function isEmailString(value) {
  return typeof value === 'string' && EMAIL_RE.test(value.trim());
}

export function isPhoneString(value) {
  if (typeof value !== 'string') return false;
  const v = value.trim();
  if (!/^[+()\d\s.-]+$/.test(v)) return false;
  const digits = v.replace(/\D/g, '');
  return digits.length >= 7 && digits.length <= 15;
}

/** Makes sure a URL can be opened: "www.a.com" -> "https://www.a.com". Returns '' for non-URLs. */
export function normalizeUrl(value) {
  if (!isUrlString(value)) return '';
  const v = value.trim();
  return /^https?:\/\//i.test(v) ? v : `https://${v}`;
}

/** "https://www.Example.com/path" -> "example.com". Returns '' when there is no host. */
export function extractDomainName(value) {
  if (typeof value !== 'string' || !value.trim()) return '';
  let v = value.trim().replace(/^[a-z][a-z0-9+.-]*:\/\//i, '');
  v = v.split(/[/?#\s]/)[0].toLowerCase();
  v = v.includes('@') ? v.slice(v.lastIndexOf('@') + 1) : v;
  v = v.split(':')[0].replace(/^www\./, '');
  return v.includes('.') ? v : '';
}

/** Removes utm_* and common click-id parameters, keeps everything else untouched. */
export function stripTrackingParams(url) {
  if (!isUrlString(url)) return url;
  const q = url.indexOf('?');
  if (q < 0) return url;
  const hash = url.indexOf('#', q);
  const fragment = hash < 0 ? '' : url.slice(hash);
  const query = url.slice(q + 1, hash < 0 ? undefined : hash);
  const kept = query.split('&').filter((p) => {
    if (!p) return false;
    const name = p.split('=')[0].toLowerCase();
    return !(name.startsWith('utm_') || TRACKING_EXACT.has(name));
  });
  return url.slice(0, q) + (kept.length ? `?${kept.join('&')}` : '') + fragment;
}

/** First column whose name contains one of the hints (case-insensitive), or null. */
export function findColumn(columns, hints) {
  for (const hint of hints) {
    const hit = columns.find((c) => c.toLowerCase().includes(hint));
    if (hit) return hit;
  }
  return null;
}
