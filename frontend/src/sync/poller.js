import { rowApi } from '../api/rowApi.js';

export function createPoller(fileId, onRows) {
  let timer = null;
  async function tick() {
    try {
      const rows = await rowApi.list(fileId);
      onRows(rows);
    } catch (err) {
      console.warn('poll failed', err);
    }
  }
  return {
    start() {
      timer = setInterval(tick, 5000);
    },
    stop() {
      if (timer) clearInterval(timer);
      timer = null;
    },
  };
}
