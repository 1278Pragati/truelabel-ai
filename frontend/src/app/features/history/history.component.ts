import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { UsersApiService } from '../../api/users-api.service';
import { ToastService } from '../../core/services/toast.service';
import { ScanResponse } from '../../core/models/user.model';
import { ApiError } from '../../core/models/api-error.model';
import { formatAbsoluteDateTime, formatRelativeTime } from '../../core/utils/date-format.util';
import { ConfirmDialogComponent } from '../../shared/components/confirm-dialog/confirm-dialog.component';
import { SkeletonComponent } from '../../shared/components/skeleton/skeleton.component';
import { SpinnerComponent } from '../../shared/components/spinner/spinner.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';

@Component({
  selector: 'app-history',
  standalone: true,
  imports: [
    RouterLink,
    ConfirmDialogComponent,
    SkeletonComponent,
    SpinnerComponent,
    ErrorStateComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="w-full">
      <!-- Saturated Cyan Halftone Back-Issues Masthead -->
      <section class="halftone-cyan border-b-[3px] border-[#21162B] py-10 px-4 sm:px-6">
        <div class="mx-auto max-w-6xl flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
          <div class="space-y-2">
            <span class="manga-box-sm bg-[#FFE58A] text-[#21162B] px-3 py-1 font-mono-data text-[10px] font-bold uppercase tracking-[0.18em] -rotate-1 inline-block">
              THE ARCHIVE · COLLECTED EDITIONS
            </span>
            <h1 class="font-display text-6xl sm:text-7xl leading-[0.88] text-[#21162B]">
              BACK <span class="font-editorial italic text-[#8528E8]">issues</span>
            </h1>
            <p class="font-masthead text-sm sm:text-base font-medium text-[#21162B]/85 max-w-lg">
              Every food label you've decoded — revisit past editions or pick 2–4 products for a side-by-side face-off!
            </p>
          </div>

          @if (scans().length > 0) {
            <button
              type="button"
              (click)="showClearConfirm.set(true)"
              class="manga-btn bg-[#FF557C] text-[#21162B] px-4 py-2 font-mono-data text-[11px] font-bold uppercase tracking-wider self-start sm:self-auto"
            >
              🗑️ Clear History
            </button>
          }
        </div>
      </section>

      <div class="mx-auto max-w-6xl px-4 py-8 sm:px-6 space-y-6">

      <!-- Initial Loading Skeleton -->
      @if (isLoading()) {
        <div class="space-y-3">
          @for (i of [1, 2, 3, 4, 5]; track i) {
            <div class="rounded-xl bg-white p-4 shadow-xs ring-1 ring-gray-200 flex items-center justify-between">
              <div class="space-y-2 w-2/3">
                <app-skeleton className="h-5 w-3/4" />
                <app-skeleton className="h-3 w-1/3" />
              </div>
              <app-skeleton className="h-8 w-16" />
            </div>
          }
        </div>
      } @else if (error()) {
        <app-error-state
          title="Could not load scan history"
          [message]="error()!"
          actionText="Try Again"
          (action)="loadInitialScans()"
        />
      } @else if (scans().length === 0) {
        <!-- Empty State -->
        <div class="manga-box-lg bg-[#FFFDF5] dark:bg-[#261836] p-12 text-center space-y-4">
          <span class="inline-block bg-[#FFE58A] border-2 border-[#21162B] px-3 py-2 text-4xl -rotate-3" aria-hidden="true">📦</span>
          <h2 class="font-display text-4xl text-[#21162B] dark:text-[#FFF5DC]">NO ISSUES YET</h2>
          <p class="font-masthead text-sm text-[#5c434b] dark:text-[#C9B7DE] max-w-sm mx-auto">
            Your archive shelf is empty! Snap your first food label to publish Issue #001.
          </p>
          <div class="pt-2">
            <a
              routerLink="/scan"
              class="inline-flex items-center gap-2 manga-btn bg-[#FF557C] text-[#21162B] px-6 py-3 font-masthead text-sm font-extrabold uppercase tracking-wider"
            >
              <span>📸</span>
              <span>Scan Your First Product</span>
            </a>
          </div>
        </div>
      } @else {
        <!-- Archived Magazine Issues Grid -->
        <div class="grid grid-cols-1 md:grid-cols-2 gap-5">
          @for (scan of scans(); track scan.scanId; let idx = $index) {
            <article
              class="manga-box bg-[#FFFDF5] dark:bg-[#261836] flex items-stretch transition-transform hover:-translate-y-1 group overflow-hidden"
              [class.ring-4]="isProductSelected(scan.productId)"
              [class.ring-[#8528E8]]="isProductSelected(scan.productId)"
            >
              <!-- Colorful Magazine Issue Spine -->
              <div
                class="w-12 shrink-0 border-r-[2.5px] border-[#21162B] flex flex-col items-center justify-between py-3 select-none"
                [class]="idx % 4 === 0 ? 'bg-[#FFE58A] text-[#21162B]' : idx % 4 === 1 ? 'bg-[#FF557C] text-[#FFF5DC]' : idx % 4 === 2 ? 'bg-[#8528E8] text-[#FFF5DC]' : 'bg-[#FF873D] text-[#21162B]'"
              >
                <span class="font-mono-data text-[10px] font-bold">#{{ scan.scanId }}</span>
                <label class="cursor-pointer" [for]="'select-product-' + scan.scanId">
                  <span class="sr-only">Select {{ scan.productName }} for comparison</span>
                  <input
                    type="checkbox"
                    [id]="'select-product-' + scan.scanId"
                    [checked]="isProductSelected(scan.productId)"
                    (change)="toggleProductSelection(scan.productId)"
                    class="h-4 w-4 accent-[#21162B] cursor-pointer"
                    [title]="isProductSelected(scan.productId) ? 'Deselect from comparison' : 'Select for comparison'"
                  />
                </label>
              </div>

              <!-- Issue Cover Content -->
              <a
                [routerLink]="['/products', scan.productId]"
                class="flex-1 min-w-0 p-4 flex flex-col justify-between gap-3"
              >
                <div class="space-y-2">
                  <div class="flex items-center gap-2 flex-wrap">
                    <span
                      class="shrink-0 font-mono-data text-[9px] uppercase font-bold px-2 py-0.5 border-2 border-[#21162B]"
                      [class]="getSourceBadgeClasses(scan.source)"
                    >
                      {{ scan.source }}
                    </span>
                    @if (scan.barcode) {
                      <span class="font-mono-data text-[10px] text-[#6C567C] dark:text-[#C9B7DE]">
                        #{{ scan.barcode }}
                      </span>
                    }
                  </div>
                  <h2 class="font-masthead text-xl font-extrabold text-[#21162B] dark:text-[#FFF5DC] group-hover:text-[#8528E8] dark:group-hover:text-[#FFE58A] leading-tight truncate">
                    {{ scan.productName }}
                  </h2>
                </div>

                <div class="flex items-center justify-between pt-2 border-t-2 border-dashed border-[#21162B]/20 dark:border-[#FFF5DC]/20">
                  <span
                    [title]="formatAbsolute(scan.scannedAt)"
                    class="font-mono-data text-[10px] text-[#6C567C] dark:text-[#C9B7DE]"
                  >
                    {{ formatRelative(scan.scannedAt) }}
                  </span>
                  <span class="font-mono-data text-[10px] font-bold uppercase text-[#8528E8] dark:text-[#54DCE0]">
                    Open Issue →
                  </span>
                </div>
              </a>

              <!-- Delete Single Entry Button -->
              <button
                type="button"
                (click)="deleteScan(scan)"
                [attr.aria-label]="'Delete scan record for ' + scan.productName"
                class="w-11 shrink-0 border-l-[2.5px] border-[#21162B] bg-[#FFF5DC] dark:bg-[#191024] hover:bg-[#FF557C] text-[#21162B] dark:text-[#FFF5DC] hover:text-[#21162B] flex items-center justify-center transition-colors"
                title="Remove from history"
              >
                <span aria-hidden="true">🗑️</span>
              </button>
            </article>
          }
        </div>

        <!-- Infinite Scroll Sentinel & Load More Fallback -->
        <div #scrollSentinel class="py-4 text-center">
          @if (hasMorePages()) {
            <div class="flex flex-col items-center gap-2">
              @if (isLoadingMore()) {
                <div class="flex items-center gap-2 text-xs text-gray-500">
                  <app-spinner size="sm" label="Loading more scans..." />
                  <span>Loading more scans...</span>
                </div>
              } @else {
                <button
                  type="button"
                  (click)="loadMoreScans()"
                  class="rounded-xl border border-gray-300 bg-white px-4 py-2 text-xs font-semibold text-gray-700 shadow-2xs hover:bg-gray-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary-600"
                >
                  Load More Scans
                </button>
              }
            </div>
          } @else if (scans().length > 0) {
            <p class="text-2xs text-gray-400">All {{ totalElements() }} scans loaded</p>
          }
        </div>
      }

      <!-- Sticky Floating Face-Off Comparison Bar -->
      @if (selectedProductIds().length > 0) {
        <div
          class="fixed bottom-20 md:bottom-6 left-4 right-4 max-w-xl mx-auto z-40 manga-box-lg bg-[#8528E8] text-[#FFF5DC] px-5 py-3.5 flex items-center justify-between gap-4"
        >
          <div class="min-w-0">
            <div class="flex items-center gap-2">
              <span class="font-display text-2xl leading-none tracking-wide text-[#FFE58A]">
                {{ selectedProductIds().length }} SELECTED
              </span>
              <span class="font-mono-data text-[10px] text-[#FFF5DC]/85">
                (2–4 products)
              </span>
            </div>
            <p class="font-masthead text-xs text-[#FFF5DC] truncate">
              {{ getComparisonHelperText() }}
            </p>
          </div>

          <div class="flex items-center gap-2 shrink-0">
            <button
              type="button"
              (click)="clearSelection()"
              class="font-mono-data text-xs font-bold uppercase px-2.5 py-1.5 text-[#FFF5DC] hover:text-[#FFE58A]"
            >
              Clear
            </button>
            <button
              type="button"
              (click)="navigateToCompare()"
              [disabled]="selectedProductIds().length < 2 || selectedProductIds().length > 4"
              class="manga-btn bg-[#FFE58A] text-[#21162B] px-4 py-2 font-masthead text-xs font-black uppercase tracking-wider disabled:opacity-40"
            >
              Compare ({{ selectedProductIds().length }}) ⚡
            </button>
          </div>
        </div>
      }

      <!-- Clear History Confirmation Dialog -->
      @if (showClearConfirm()) {
        <app-confirm-dialog
          title="Clear All Scan History"
          message="Are you sure you want to delete your entire scan history? This action cannot be undone."
          confirmText="Clear History"
          (confirmed)="executeClearHistory()"
          (cancelled)="showClearConfirm.set(false)"
        />
      }
    </div>
    </div>
  `,
})
export class HistoryComponent implements OnInit, OnDestroy {
  private readonly usersApi = inject(UsersApiService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly scrollSentinel = viewChild<ElementRef<HTMLElement>>('scrollSentinel');

  readonly scans = signal<ScanResponse[]>([]);
  readonly currentPage = signal<number>(0);
  readonly totalPages = signal<number>(1);
  readonly totalElements = signal<number>(0);
  readonly isLoading = signal<boolean>(true);
  readonly isLoadingMore = signal<boolean>(false);
  readonly error = signal<string | null>(null);

  readonly selectedProductIds = signal<number[]>([]);
  readonly showClearConfirm = signal<boolean>(false);

  readonly hasMorePages = computed(() => this.currentPage() + 1 < this.totalPages());

  private intersectionObserver: IntersectionObserver | null = null;

  ngOnInit(): void {
    this.loadInitialScans();
  }

  ngOnDestroy(): void {
    this.disconnectObserver();
  }

  loadInitialScans(): void {
    this.isLoading.set(true);
    this.error.set(null);
    this.currentPage.set(0);

    this.usersApi.getUserScans(0, 20).subscribe({
      next: (res) => {
        this.scans.set(res.content || []);
        this.totalPages.set(res.totalPages || 1);
        this.totalElements.set(res.totalElements || 0);
        this.isLoading.set(false);
        this.setupIntersectionObserver();
      },
      error: (err: unknown) => {
        this.isLoading.set(false);
        this.error.set(err instanceof ApiError ? err.friendlyMessage : 'Failed to load scan history.');
      },
    });
  }

  loadMoreScans(): void {
    if (this.isLoadingMore() || !this.hasMorePages()) return;

    this.isLoadingMore.set(true);
    const nextPage = this.currentPage() + 1;

    this.usersApi.getUserScans(nextPage, 20).subscribe({
      next: (res) => {
        const newItems = res.content || [];
        this.scans.update((prev) => [...prev, ...newItems]);
        this.currentPage.set(nextPage);
        this.totalPages.set(res.totalPages || 1);
        this.totalElements.set(res.totalElements || 0);
        this.isLoadingMore.set(false);
      },
      error: (err: unknown) => {
        this.isLoadingMore.set(false);
        this.toast.error(err instanceof ApiError ? err.friendlyMessage : 'Could not load older scans.');
      },
    });
  }

  // Deletion with Optimistic Update and Rollback
  deleteScan(scanToDelete: ScanResponse): void {
    const originalList = this.scans();
    const originalSelected = this.selectedProductIds();

    // Optimistically remove from state
    this.scans.update((list) => list.filter((s) => s.scanId !== scanToDelete.scanId));
    this.totalElements.update((cnt) => Math.max(0, cnt - 1));

    // If no more scans have this productId, deselect
    const hasRemainingWithProductId = this.scans().some((s) => s.productId === scanToDelete.productId);
    if (!hasRemainingWithProductId) {
      this.selectedProductIds.update((ids) => ids.filter((id) => id !== scanToDelete.productId));
    }

    this.usersApi.deleteScan(scanToDelete.scanId).subscribe({
      next: () => {
        this.toast.info('Scan removed from history');
      },
      error: (err: unknown) => {
        // Rollback on failure
        this.scans.set(originalList);
        this.selectedProductIds.set(originalSelected);
        this.totalElements.set(originalList.length);
        this.toast.error(err instanceof ApiError ? err.friendlyMessage : 'Failed to delete scan record.');
      },
    });
  }

  executeClearHistory(): void {
    this.showClearConfirm.set(false);
    this.usersApi.clearScanHistory().subscribe({
      next: () => {
        this.scans.set([]);
        this.selectedProductIds.set([]);
        this.totalElements.set(0);
        this.totalPages.set(1);
        this.toast.success('Scan history cleared successfully');
      },
      error: (err: unknown) => {
        this.toast.error(err instanceof ApiError ? err.friendlyMessage : 'Failed to clear scan history.');
      },
    });
  }

  // Comparison Selection (Deduplicated by productId)
  isProductSelected(productId: number): boolean {
    return this.selectedProductIds().includes(productId);
  }

  toggleProductSelection(productId: number): void {
    const current = this.selectedProductIds();
    if (current.includes(productId)) {
      this.selectedProductIds.set(current.filter((id) => id !== productId));
    } else {
      if (current.length >= 4) {
        this.toast.info('You can compare a maximum of 4 products at once');
        return;
      }
      this.selectedProductIds.set([...current, productId]);
    }
  }

  clearSelection(): void {
    this.selectedProductIds.set([]);
  }

  navigateToCompare(): void {
    const ids = this.selectedProductIds();
    if (ids.length >= 2 && ids.length <= 4) {
      this.router.navigate(['/compare'], { queryParams: { ids: ids.join(',') } });
    }
  }

  getComparisonHelperText(): string {
    const count = this.selectedProductIds().length;
    if (count === 1) return 'Pick at least 1 more product';
    if (count >= 2 && count <= 4) return 'Ready to compare side-by-side';
    return 'Select 2 to 4 products';
  }

  getSourceBadgeClasses(source: string): string {
    switch (source?.toUpperCase()) {
      case 'BARCODE':
        return 'bg-[#54DCE0] text-[#21162B]';
      case 'IMAGE':
        return 'bg-[#FFE58A] text-[#21162B]';
      case 'URL':
        return 'bg-[#B9A5FF] text-[#21162B]';
      default:
        return 'bg-[#FFF5DC] text-[#21162B]';
    }
  }

  formatRelative(dateStr: string): string {
    return formatRelativeTime(dateStr);
  }

  formatAbsolute(dateStr: string): string {
    return formatAbsoluteDateTime(dateStr);
  }

  private setupIntersectionObserver(): void {
    if (typeof window === 'undefined' || !('IntersectionObserver' in window)) return;
    this.disconnectObserver();

    setTimeout(() => {
      const sentinel = this.scrollSentinel()?.nativeElement;
      if (!sentinel) return;

      this.intersectionObserver = new IntersectionObserver((entries) => {
        if (entries[0].isIntersecting && this.hasMorePages() && !this.isLoadingMore()) {
          this.loadMoreScans();
        }
      });
      this.intersectionObserver.observe(sentinel);
    }, 200);
  }

  private disconnectObserver(): void {
    if (this.intersectionObserver) {
      this.intersectionObserver.disconnect();
      this.intersectionObserver = null;
    }
  }
}
