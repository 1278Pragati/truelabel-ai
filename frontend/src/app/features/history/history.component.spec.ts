import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HistoryComponent } from './history.component';
import { UsersApiService } from '../../api/users-api.service';
import { ToastService } from '../../core/services/toast.service';
import { PageResponseScanResponse, ScanResponse } from '../../core/models/user.model';
import { ApiError } from '../../core/models/api-error.model';

describe('HistoryComponent', () => {
  let component: HistoryComponent;
  let fixture: ComponentFixture<HistoryComponent>;

  let usersApiMock: {
    getUserScans: ReturnType<typeof vi.fn>;
    deleteScan: ReturnType<typeof vi.fn>;
    clearScanHistory: ReturnType<typeof vi.fn>;
  };

  let toastMock: {
    info: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
    success: ReturnType<typeof vi.fn>;
  };

  let router: Router;

  const dummyScans: ScanResponse[] = [
    {
      scanId: 101,
      productId: 1,
      productName: 'Oat Milk',
      source: 'BARCODE',
      barcode: '73513537',
      scannedAt: '2026-10-25T10:00:00Z',
    },
    {
      scanId: 102,
      productId: 2,
      productName: 'Nutty Granola',
      source: 'IMAGE',
      scannedAt: '2026-10-25T11:00:00Z',
    },
    {
      scanId: 103,
      productId: 1, // Repeat scan of product 1
      productName: 'Oat Milk',
      source: 'BARCODE',
      barcode: '73513537',
      scannedAt: '2026-10-25T12:00:00Z',
    },
    {
      scanId: 104,
      productId: 3,
      productName: 'Dark Chocolate',
      source: 'URL',
      scannedAt: '2026-10-25T13:00:00Z',
    },
  ];

  const dummyPage: PageResponseScanResponse = {
    content: dummyScans,
    page: 0,
    size: 20,
    totalElements: 4,
    totalPages: 1,
  };

  beforeEach(async () => {
    usersApiMock = {
      getUserScans: vi.fn().mockReturnValue(of(dummyPage)),
      deleteScan: vi.fn().mockReturnValue(of(undefined)),
      clearScanHistory: vi.fn().mockReturnValue(of(undefined)),
    };

    toastMock = {
      info: vi.fn(),
      error: vi.fn(),
      success: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [HistoryComponent],
      providers: [
        provideRouter([]),
        { provide: UsersApiService, useValue: usersApiMock },
        { provide: ToastService, useValue: toastMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(HistoryComponent);
    component = fixture.componentInstance;
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');
    fixture.detectChanges();
  });

  it('should load initial scans on init and render rows', () => {
    expect(usersApiMock.getUserScans).toHaveBeenCalledWith(0, 20);
    expect(component.scans().length).toBe(4);

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Oat Milk');
    expect(compiled.textContent).toContain('Nutty Granola');
  });

  it('should delete a scan optimistically and call API', () => {
    const scanToDelete = dummyScans[1]; // Nutty Granola (scanId 102)

    component.deleteScan(scanToDelete);

    // Immediately removed from signal
    expect(component.scans().some((s) => s.scanId === 102)).toBe(false);
    expect(usersApiMock.deleteScan).toHaveBeenCalledWith(102);
    expect(toastMock.info).toHaveBeenCalledWith(expect.stringContaining('removed'));
  });

  it('should rollback deletion on API error', () => {
    const scanToDelete = dummyScans[0];
    const error = new ApiError(500, 'INTERNAL_ERROR', 'Server error', 'Failed to delete');
    usersApiMock.deleteScan.mockReturnValue(throwError(() => error));

    component.deleteScan(scanToDelete);

    // Rollback: scan is restored
    expect(component.scans().length).toBe(4);
    expect(component.scans().some((s) => s.scanId === 101)).toBe(true);
    expect(toastMock.error).toHaveBeenCalled();
  });

  it('should clear all scan history after confirmation', () => {
    component.executeClearHistory();

    expect(usersApiMock.clearScanHistory).toHaveBeenCalled();
    expect(component.scans()).toEqual([]);
    expect(component.selectedProductIds()).toEqual([]);
    expect(toastMock.success).toHaveBeenCalledWith(expect.stringContaining('cleared'));
  });

  describe('Comparison selection mode', () => {
    it('should toggle selection and dedupe by productId', () => {
      // Select product 1
      component.toggleProductSelection(1);
      expect(component.isProductSelected(1)).toBe(true);
      expect(component.selectedProductIds()).toEqual([1]);

      // Both scan 101 and scan 103 share productId 1
      expect(component.isProductSelected(1)).toBe(true);

      // Select product 2
      component.toggleProductSelection(2);
      expect(component.selectedProductIds()).toEqual([1, 2]);

      // Deselect product 1
      component.toggleProductSelection(1);
      expect(component.selectedProductIds()).toEqual([2]);
    });

    it('should prohibit selecting more than 4 distinct products', () => {
      component.selectedProductIds.set([1, 2, 3, 4]);

      // Attempt to select product 5
      component.toggleProductSelection(5);

      expect(component.selectedProductIds().length).toBe(4);
      expect(toastMock.info).toHaveBeenCalledWith(expect.stringContaining('maximum of 4'));
    });

    it('should navigate to /compare when between 2 and 4 products are selected', () => {
      component.selectedProductIds.set([1, 2, 3]);

      component.navigateToCompare();

      expect(router.navigate).toHaveBeenCalledWith(['/compare'], {
        queryParams: { ids: '1,2,3' },
      });
    });

    it('should not navigate to /compare if fewer than 2 products are selected', () => {
      component.selectedProductIds.set([1]);

      component.navigateToCompare();

      expect(router.navigate).not.toHaveBeenCalled();
    });
  });
});
