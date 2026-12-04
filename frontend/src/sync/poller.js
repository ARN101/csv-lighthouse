/**
 * Asks the server for changes every few seconds (short polling, no WebSockets).
 * fetchChanges(sinceIso) -> Promise<{serverTime, ...}>, onChanges(changes) is called for each answer.
 * The next "since" is serverTime minus 2 seconds: merge is idempotent, so a little overlap is safe
 * and it protects against rows written at nearly the same moment as the poll.
 */
export function createPoller({ fetchChanges, onChanges, onStatus = () => {}, intervalMs = 5000, overlapMs = 2000, since = new Date() }) {
  let timer = null;
  let cursor = since.toISOString();
  let running = false;

  async function tick() {
    if (!running) return;
    if (!document.hidden) {
      try {
        const changes = await fetchChanges(cursor);
        cursor = new Date(new Date(changes.serverTime).getTime() - overlapMs).toISOString();
        onChanges(changes);
        onStatus({ online: true, at: new Date() });
      } catch (e) {
        onStatus({ online: false, at: new Date(), error: e });
      }
    }
    if (running) timer = setTimeout(tick, intervalMs);
  }

  return {
    start() {
      if (running) return;
      running = true;
      timer = setTimeout(tick, intervalMs);
    },
    stop() {
      running = false;
      clearTimeout(timer);
    },
    pollNow() {
      clearTimeout(timer);
      return tick();
    },
  };
}
