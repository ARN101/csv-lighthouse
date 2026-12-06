import { describe, expect, it } from 'vitest';
import { escapeHtml, statusLabel, timeAgo } from './format.js';
import { safeCell, toCsv } from './csv.js';

describe('escapeHtml', () => {
  it('escapes every dangerous character', () => {
    expect(escapeHtml('<img src=x onerror="a()">&\'')).toBe('&lt;img src=x onerror=&quot;a()&quot;&gt;&amp;&#39;');
  });
  it('handles null', () => expect(escapeHtml(null)).toBe(''));
});

describe('timeAgo', () => {
  const now = Date.parse('2026-01-01T12:00:00Z');
  it('formats minutes, hours and days', () => {
    expect(timeAgo('2026-01-01T11:59:50Z', now)).toBe('just now');
    expect(timeAgo('2026-01-01T11:30:00Z', now)).toBe('30 min ago');
    expect(timeAgo('2026-01-01T09:00:00Z', now)).toBe('3 h ago');
    expect(timeAgo('2025-12-30T12:00:00Z', now)).toBe('2 d ago');
  });
});

describe('statusLabel', () => {
  it('maps status codes to words', () => {
    expect(statusLabel('FOLLOW_UP')).toBe('Follow-up');
    expect(statusLabel(null)).toBe('No status');
  });
});

describe('csv helpers', () => {
  it('prefixes formula cells', () => {
    expect(safeCell('=1+1')).toBe("'=1+1");
    expect(safeCell('+5')).toBe("'+5");
    expect(safeCell('hello')).toBe('hello');
    expect(safeCell(null)).toBe('');
  });
  it('builds CSV with a BOM and quoting', () => {
    const csv = toCsv(['A', 'B'], [{ A: 'x,y', B: '=SUM(1)' }]);
    expect(csv.startsWith('\uFEFFA,B')).toBe(true);
    expect(csv).toContain('"x,y"');
    expect(csv).toContain("'=SUM(1)");
  });
});
