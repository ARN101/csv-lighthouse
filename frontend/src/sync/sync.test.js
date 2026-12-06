import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { mergeChanges, sortedRows } from './merge.js';
import { createPoller } from './poller.js';

const row = (id, version, extra = {}) => ({ id, version, position: id * 10, data: {}, ...extra });

describe('mergeChanges', () => {
  it('adds new rows and replaces older versions', () => {
    const rows = new Map([[1, row(1, 0)]]);
    const changed = mergeChanges(rows, { rows: [row(1, 1, { status: 'HOT' }), row(2, 0)], deletedIds: [] });
    expect(changed).toBe(true);
    expect(rows.get(1).status).toBe('HOT');
    expect(rows.has(2)).toBe(true);
  });
  it('ignores rows that are not newer', () => {
    const rows = new Map([[1, row(1, 3, { status: 'HOT' })]]);
    expect(mergeChanges(rows, { rows: [row(1, 3), row(1, 2)], deletedIds: [] })).toBe(false);
    expect(rows.get(1).status).toBe('HOT');
  });
  it('skips rows with a pending local edit', () => {
    const rows = new Map([[1, row(1, 0, { status: 'HOT' })]]);
    expect(mergeChanges(rows, { rows: [row(1, 5)], deletedIds: [] }, new Set([1]))).toBe(false);
    expect(rows.get(1).version).toBe(0);
  });
  it('removes deleted rows', () => {
    const rows = new Map([[1, row(1, 0)], [2, row(2, 0)]]);
    expect(mergeChanges(rows, { rows: [], deletedIds: [2, 99] })).toBe(true);
    expect([...rows.keys()]).toEqual([1]);
  });
  it('sorts rows by position', () => {
    const rows = new Map([[2, row(2, 0)], [1, row(1, 0)]]);
    expect(sortedRows(rows).map((r) => r.id)).toEqual([1, 2]);
  });
});

describe('createPoller', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('polls every interval, passes since with a small overlap and reports status', async () => {
    const seen = [];
    const fetchChanges = vi.fn(async (since) => { seen.push(since); return { serverTime: '2026-01-01T10:00:10.000Z' }; });
    const onChanges = vi.fn();
    const onStatus = vi.fn();
    const poller = createPoller({ fetchChanges, onChanges, onStatus, intervalMs: 5000, since: new Date('2026-01-01T10:00:00Z') });
    poller.start();
    await vi.advanceTimersByTimeAsync(5000);
    await vi.advanceTimersByTimeAsync(5000);
    expect(fetchChanges).toHaveBeenCalledTimes(2);
    expect(seen[0]).toBe('2026-01-01T10:00:00.000Z');
    expect(seen[1]).toBe('2026-01-01T10:00:08.000Z');   // serverTime minus 2 s overlap
    expect(onChanges).toHaveBeenCalledTimes(2);
    expect(onStatus).toHaveBeenLastCalledWith(expect.objectContaining({ online: true }));
    poller.stop();
    await vi.advanceTimersByTimeAsync(20000);
    expect(fetchChanges).toHaveBeenCalledTimes(2);
  });

  it('reports offline when the request fails and keeps trying', async () => {
    const fetchChanges = vi.fn().mockRejectedValueOnce(new Error('down')).mockResolvedValue({ serverTime: '2026-01-01T10:00:10Z' });
    const onStatus = vi.fn();
    const poller = createPoller({ fetchChanges, onChanges: vi.fn(), onStatus, intervalMs: 1000 });
    poller.start();
    await vi.advanceTimersByTimeAsync(1000);
    expect(onStatus).toHaveBeenLastCalledWith(expect.objectContaining({ online: false }));
    await vi.advanceTimersByTimeAsync(1000);
    expect(onStatus).toHaveBeenLastCalledWith(expect.objectContaining({ online: true }));
    poller.stop();
  });
});
