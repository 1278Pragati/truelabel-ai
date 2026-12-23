import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ScanComponent } from './scan.component';
import { ProductsApiService } from '../../api/products-api.service';
import { ToastService } from '../../core/services/toast.service';
import { ApiError } from '../../core/models/api-error.model';
import { ProductResponse } from '../../core/models/product.model';

describe('ScanComponent', () => {
  let component: ScanComponent;
  let fixture: ComponentFixture<ScanComponent>;
  let productsApiMock: {
    uploadLabelImage: ReturnType<typeof vi.fn>;
    supplementProductLabelImages: ReturnType<typeof vi.fn>;
  };
  let toastMock: {
    success: ReturnType<typeof vi.fn>;
    info: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
  };
  let queryParamMap$: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let routerMock: {
    navigate: ReturnType<typeof vi.fn>;
  };

  const dummyProduct: ProductResponse = {
    id: 42,
    productName: 'Organic Almond Milk',
    inputType: 'IMAGE',
    ingredients: [],
    claims: [],
    composition: {},
    dataCompleteness: { status: 'COMPLETE', missingFields: [] },
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  };

  beforeEach(async () => {
    vi.useFakeTimers();

    productsApiMock = {
      uploadLabelImage: vi.fn(),
      supplementProductLabelImages: vi.fn(),
    };

    toastMock = {
      success: vi.fn(),
      info: vi.fn(),
      error: vi.fn(),
    };

    routerMock = {
      navigate: vi.fn(),
    };

    queryParamMap$ = new BehaviorSubject(convertToParamMap({}));

    await TestBed.configureTestingModule({
      imports: [ScanComponent],
      providers: [
        { provide: ProductsApiService, useValue: productsApiMock },
        { provide: ToastService, useValue: toastMock },
        { provide: Router, useValue: routerMock },
        {
          provide: ActivatedRoute,
          useValue: { queryParamMap: queryParamMap$.asObservable() },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ScanComponent);
    component = fixture.componentInstance;
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('should render photo-only scanning UI without barcode or URL tabs', () => {
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Scan Label Photos');
    expect(el.querySelector('#tab-barcode')).toBeNull();
    expect(el.querySelector('#tab-url')).toBeNull();
    expect(el.textContent).not.toContain('Barcode Scanner');
    expect(el.textContent).not.toContain('Web Page URL');
  });

  it('should read targetProductId and targetProductName from query params', () => {
    queryParamMap$.next(convertToParamMap({ productId: '99', productName: 'Oat Cereal' }));
    fixture.detectChanges();

    expect(component.targetProductId()).toBe(99);
    expect(component.targetProductName()).toBe('Oat Cereal');
  });

  describe('Label Photo Upload flow', () => {
    it('should reject unsupported file types', async () => {
      const pdfFile = new File(['dummy'], 'doc.pdf', { type: 'application/pdf' });
      await component.processSelectedFile(pdfFile);
      expect(component.uploadError()).toContain('Unsupported image format');
      expect(component.selectedImageBlob()).toBeNull();
    });

    it('should upload valid image blob and navigate on 201', () => {
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      productsApiMock.uploadLabelImage.mockReturnValue(
        of(
          { type: 'PROGRESS', progressPercentage: 50 },
          { type: 'RESPONSE', statusCode: 201, product: dummyProduct },
        ),
      );

      component.startImageUpload();

      expect(component.uploadProgress()).toBe(50);
      expect(component.isUploading()).toBe(false);
      expect(toastMock.success).toHaveBeenCalledWith('Added new product to catalog');
      expect(routerMock.navigate).toHaveBeenCalledWith(['/products', 42]);
    });

    it('should handle 429 rate limit with retry countdown', () => {
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      const rateLimitErr = new ApiError(
        429,
        'RATE_LIMITED',
        'Rate limit exceeded',
        'Rate limit exceeded',
        undefined,
        undefined,
        10,
      );

      productsApiMock.uploadLabelImage.mockReturnValue(throwError(() => rateLimitErr));

      component.startImageUpload();

      expect(component.isUploading()).toBe(false);
      expect(component.canRetryUpload()).toBe(true);
      expect(component.retryCountdown()).toBe(10);
      expect(component.uploadError()).toContain('Rate limit reached');

      vi.advanceTimersByTime(3000);
      expect(component.retryCountdown()).toBe(7);

      vi.advanceTimersByTime(7000);
      expect(component.retryCountdown()).toBe(0);
    });

    it('should handle 502 error gracefully with retry option', () => {
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      const badGwErr = new ApiError(502, 'EXTERNAL_SERVICE_ERROR', 'Upstream error', 'Upstream error');

      productsApiMock.uploadLabelImage.mockReturnValue(throwError(() => badGwErr));

      component.startImageUpload();

      expect(component.uploadError()).toContain('Vision AI service timed out');
      expect(component.canRetryUpload()).toBe(true);
    });

    it('should handle 422 error gracefully showing server extraction message', () => {
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      const unprocessableErr = new ApiError(
        422,
        'INSUFFICIENT_LABEL_DATA',
        'Could not read nutrition table',
        'Could not read nutrition table',
      );

      productsApiMock.uploadLabelImage.mockReturnValue(throwError(() => unprocessableErr));

      component.startImageUpload();

      expect(component.uploadError()).toContain('Could not read nutrition table');
      expect(component.canRetryUpload()).toBe(true);
    });

    it('should supplement existing product when targetProductId is set', () => {
      component.targetProductId.set(42);
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      productsApiMock.supplementProductLabelImages.mockReturnValue(of(dummyProduct));

      component.startImageUpload();

      expect(productsApiMock.supplementProductLabelImages).toHaveBeenCalledWith(42, [expect.any(Blob)]);
      expect(toastMock.success).toHaveBeenCalledWith('Updated product with label photo details');
      expect(routerMock.navigate).toHaveBeenCalledWith(['/products', 42]);
    });

    it('should clear selected image state', () => {
      component.selectedImagePreview.set('blob:mock');
      component.selectedImageBlob.set(new Blob(['img'], { type: 'image/jpeg' }));
      component.selectedFileName.set('label.jpg');
      component.uploadError.set('Some error');

      component.clearSelectedImage();

      expect(component.selectedImagePreview()).toBeNull();
      expect(component.selectedImageBlob()).toBeNull();
      expect(component.selectedFileName()).toBeNull();
      expect(component.uploadError()).toBeNull();
    });
  });
});
