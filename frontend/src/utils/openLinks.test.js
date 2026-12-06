import { describe, expect, it, vi } from 'vitest';
import { openUrlsInTabs } from './openLinks.js';

describe('openUrlsInTabs', () => {
  it('opens every url and reports all as opened', () => {
    const open = vi.fn(() => ({}));
    const res = openUrlsInTabs(['https://a.com', 'https://b.com', 'https://c.com'], open);
    expect(open).toHaveBeenCalledTimes(3);
    expect(res).toEqual({ opened: [0, 1, 2], blocked: [] });
  });

  it('keeps trying after a blocked pop-up and reports which were blocked', () => {
    // browsers typically allow the first pop-up and block the rest
    const open = vi.fn().mockReturnValueOnce({}).mockReturnValue(null);
    const res = openUrlsInTabs(['https://a.com', 'https://b.com', 'https://c.com'], open);
    expect(open).toHaveBeenCalledTimes(3);
    expect(res).toEqual({ opened: [0], blocked: [1, 2] });
  });

  it('treats a throwing open call as blocked', () => {
    const open = vi.fn(() => { throw new Error('nope'); });
    expect(openUrlsInTabs(['https://a.com'], open)).toEqual({ opened: [], blocked: [0] });
  });

  it('clears opener on opened windows', () => {
    const win = { opener: 'x' };
    openUrlsInTabs(['https://a.com'], () => win);
    expect(win.opener).toBeNull();
  });

  it('returns empty lists for no urls', () => {
    expect(openUrlsInTabs([], vi.fn())).toEqual({ opened: [], blocked: [] });
  });
});
