/** Tiny event bus (Observer pattern) so table, drawer and poller do not know each other. */
export function createBus() {
  const handlers = new Map();
  return {
    on(event, fn) {
      if (!handlers.has(event)) handlers.set(event, new Set());
      handlers.get(event).add(fn);
      return () => handlers.get(event).delete(fn);
    },
    emit(event, payload) {
      (handlers.get(event) || []).forEach((fn) => fn(payload));
    },
  };
}
