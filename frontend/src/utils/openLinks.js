// Pure helper for opening many links at once. Tested with Vitest.

/**
 * Tries to open every url in a new tab.
 * Browsers allow only one pop-up per click unless the user allows pop-ups for the site, so some
 * calls may return null. We report which urls opened and which were blocked instead of guessing.
 * @param {string[]} urls
 * @param {(url: string) => (Window | null)} [open]
 * @returns {{ opened: number[], blocked: number[] }} indexes into `urls`
 */
export function openUrlsInTabs(urls, open = (u) => window.open(u, '_blank')) {
  const opened = [];
  const blocked = [];
  urls.forEach((url, i) => {
    let w = null;
    try {
      w = open(url);
    } catch {
      w = null;
    }
    if (w) {
      try { w.opener = null; } catch { /* cross-origin window: ignore */ }
      opened.push(i);
    } else {
      blocked.push(i);
    }
  });
  return { opened, blocked };
}
