import { describe, expect, it } from 'vitest';
import { formatAbsoluteDateTime, formatRelativeTime } from './date-format.util';

describe('DateFormatUtil', () => {
  it('should return empty string for null or empty dates', () => {
    expect(formatRelativeTime(null)).toBe('');
    expect(formatRelativeTime('')).toBe('');
    expect(formatAbsoluteDateTime(null)).toBe('');
  });

  it('should format recent times as Just now', () => {
    const recent = new Date(Date.now() - 30 * 1000).toISOString();
    expect(formatRelativeTime(recent)).toBe('Just now');
  });

  it('should format minutes ago', () => {
    const minsAgo = new Date(Date.now() - 15 * 60 * 1000).toISOString();
    expect(formatRelativeTime(minsAgo)).toBe('15m ago');
  });

  it('should format hours ago', () => {
    const hoursAgo = new Date(Date.now() - 3 * 60 * 60 * 1000).toISOString();
    expect(formatRelativeTime(hoursAgo)).toBe('3h ago');
  });

  it('should format days ago', () => {
    const daysAgo = new Date(Date.now() - 2 * 24 * 60 * 60 * 1000).toISOString();
    expect(formatRelativeTime(daysAgo)).toBe('2d ago');
  });

  it('should format absolute dates cleanly', () => {
    const dateStr = '2026-10-25T14:30:00Z';
    const formatted = formatAbsoluteDateTime(dateStr);
    expect(formatted.length).toBeGreaterThan(0);
  });
});
