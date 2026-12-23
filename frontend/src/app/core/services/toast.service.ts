import { Injectable, signal } from '@angular/core';

export type ToastVariant = 'success' | 'error' | 'info';

export interface ToastItem {
  id: string;
  message: string;
  variant: ToastVariant;
  durationMs: number;
}

@Injectable({
  providedIn: 'root',
})
export class ToastService {
  private readonly toastsSignal = signal<ToastItem[]>([]);
  readonly toasts = this.toastsSignal.asReadonly();

  show(message: string, variant: ToastVariant = 'info', durationMs = 4000): string {
    const id = `toast-${Date.now()}-${Math.random().toString(36).substring(2, 9)}`;
    const newItem: ToastItem = { id, message, variant, durationMs };

    this.toastsSignal.update((current) => [...current, newItem]);

    if (durationMs > 0) {
      setTimeout(() => {
        this.dismiss(id);
      }, durationMs);
    }

    return id;
  }

  success(message: string, durationMs = 4000): string {
    return this.show(message, 'success', durationMs);
  }

  error(message: string, durationMs = 6000): string {
    return this.show(message, 'error', durationMs);
  }

  info(message: string, durationMs = 4000): string {
    return this.show(message, 'info', durationMs);
  }

  dismiss(id: string): void {
    this.toastsSignal.update((current) => current.filter((t) => t.id !== id));
  }

  clear(): void {
    this.toastsSignal.set([]);
  }
}
