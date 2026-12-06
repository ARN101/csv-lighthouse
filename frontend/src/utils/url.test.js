import { describe, expect, it } from 'vitest';
import { extractDomainName, findColumn, isEmailString, isPhoneString, isUrlString, normalizeUrl, stripTrackingParams } from './url.js';

describe('isUrlString', () => {
  it.each(['https://a.com', 'http://a.com/x?y=1', 'www.a.com', ' https://a.com '])('accepts %s', (v) => expect(isUrlString(v)).toBe(true));
  it.each(['a.com', 'hello world', '', null, undefined, 42])('rejects %s', (v) => expect(isUrlString(v)).toBe(false));
});

describe('normalizeUrl', () => {
  it('adds https to www links', () => expect(normalizeUrl('www.a.com')).toBe('https://www.a.com'));
  it('keeps full links', () => expect(normalizeUrl('http://a.com')).toBe('http://a.com'));
  it('returns empty text for non-links', () => expect(normalizeUrl('nope')).toBe(''));
});

describe('extractDomainName', () => {
  it.each([
    ['https://www.Example.com/path?x=1', 'example.com'],
    ['http://example.com:8080/a', 'example.com'],
    ['www.example.org', 'example.org'],
    ['example.io/page', 'example.io'],
    ['not a url', ''],
    ['', ''],
    [null, ''],
  ])('%s -> %s', (input, expected) => expect(extractDomainName(input)).toBe(expected));
});

describe('stripTrackingParams', () => {
  it('removes utm and click ids but keeps real params and the fragment', () => {
    expect(stripTrackingParams('https://a.com/p?utm_source=x&id=5&fbclid=1#top')).toBe('https://a.com/p?id=5#top');
  });
  it('drops the question mark when nothing is left', () => {
    expect(stripTrackingParams('https://a.com/?utm_medium=mail')).toBe('https://a.com/');
  });
  it('leaves non-links alone', () => expect(stripTrackingParams('utm_source=x')).toBe('utm_source=x'));
});

describe('isEmailString / isPhoneString', () => {
  it('recognises emails', () => {
    expect(isEmailString('a@b.co')).toBe(true);
    expect(isEmailString('a@b')).toBe(false);
  });
  it('recognises phone numbers', () => {
    expect(isPhoneString('+1 (555) 123-4567')).toBe(true);
    expect(isPhoneString('12')).toBe(false);
    expect(isPhoneString('call me')).toBe(false);
  });
});

describe('findColumn', () => {
  it('finds the first column matching a hint', () => {
    expect(findColumn(['Company Name', 'Website URL', 'Email'], ['website', 'url'])).toBe('Website URL');
    expect(findColumn(['A', 'B'], ['website'])).toBeNull();
  });
});
