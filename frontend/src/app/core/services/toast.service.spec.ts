import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastService } from './toast.service';

describe('ToastService', () => {
  let service: ToastService;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [ToastService],
    });
    service = TestBed.inject(ToastService);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('should initialize with an empty toast list', () => {
    expect(service.toasts()).toEqual([]);
  });

  it('should add a toast item', () => {
    service.show('Test notification', 'info');
    const items = service.toasts();
    expect(items.length).toBe(1);
    expect(items[0].message).toBe('Test notification');
    expect(items[0].variant).toBe('info');
  });

  it('should support convenience methods success, error, info', () => {
    service.success('Operation succeeded');
    service.error('Operation failed');
    service.info('Info message');

    const items = service.toasts();
    expect(items.length).toBe(3);
    expect(items[0].variant).toBe('success');
    expect(items[1].variant).toBe('error');
    expect(items[2].variant).toBe('info');
  });

  it('should auto-dismiss toast after durationMs', () => {
    service.show('Auto dismiss', 'info', 3000);
    expect(service.toasts().length).toBe(1);

    vi.advanceTimersByTime(2999);
    expect(service.toasts().length).toBe(1);

    vi.advanceTimersByTime(2);
    expect(service.toasts().length).toBe(0);
  });

  it('should manually dismiss toast by ID', () => {
    const id1 = service.show('Msg 1', 'info', 0);
    const id2 = service.show('Msg 2', 'info', 0);
    expect(service.toasts().length).toBe(2);

    service.dismiss(id1);
    const remaining = service.toasts();
    expect(remaining.length).toBe(1);
    expect(remaining[0].id).toBe(id2);
  });

  it('should clear all toasts', () => {
    service.show('Msg 1', 'info', 0);
    service.show('Msg 2', 'info', 0);
    expect(service.toasts().length).toBe(2);

    service.clear();
    expect(service.toasts().length).toBe(0);
  });
});
