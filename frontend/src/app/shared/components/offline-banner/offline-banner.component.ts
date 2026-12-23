import { ChangeDetectionStrategy, Component, HostListener, signal } from '@angular/core';

@Component({
  selector: 'app-offline-banner',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (isOffline()) {
      <div
        role="status"
        aria-live="polite"
        class="bg-amber-600 text-white px-4 py-2 text-xs font-semibold flex items-center justify-center gap-2 shadow-sm z-50 sticky top-0"
      >
        <span aria-hidden="true">📡</span>
        <span>You are currently offline. Product scans and updates require an internet connection.</span>
      </div>
    }
  `,
})
export class OfflineBannerComponent {
  readonly isOffline = signal<boolean>(
    typeof navigator !== 'undefined' ? !navigator.onLine : false,
  );

  @HostListener('window:offline')
  onOffline(): void {
    this.isOffline.set(true);
  }

  @HostListener('window:online')
  onOnline(): void {
    this.isOffline.set(false);
  }
}
