import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { ProductsApiService, UploadProgressEvent } from '../../api/products-api.service';
import { ToastService } from '../../core/services/toast.service';
import { ApiError } from '../../core/models/api-error.model';
import { ProductResponse } from '../../core/models/product.model';
import {
  compressImage,
  isValidImageType,
  MAX_IMAGE_SIZE_BYTES,
} from '../../core/utils/image-compressor.util';
import { SpinnerComponent } from '../../shared/components/spinner/spinner.component';
import { MascotSnackComponent } from '../../shared/components/zine/mascot-snack.component';
import { SparkleDoodleComponent } from '../../shared/components/zine/editorial-doodles.component';

export interface SelectedLabelPhoto {
  id: string;
  fileName: string;
  previewUrl: string;
  blob: Blob;
  sizeLabel: string;
}

export const MAX_LABEL_PHOTOS = 5;

@Component({
  selector: 'app-scan',
  standalone: true,
  imports: [SpinnerComponent, MascotSnackComponent, SparkleDoodleComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './scan.component.html',
})
export class ScanComponent implements OnInit {
  private readonly productsApi = inject(ProductsApiService);
  private readonly route = inject(ActivatedRoute, { optional: true });
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly fileInput = viewChild<ElementRef<HTMLInputElement>>('fileInput');
  readonly cameraInput = viewChild<ElementRef<HTMLInputElement>>('cameraInput');

  readonly targetProductId = signal<number | null>(null);
  readonly targetProductName = signal<string | null>(null);

  // Label Photo Mode State (supports 1..5 photos per product)
  readonly maxPhotos = MAX_LABEL_PHOTOS;
  readonly isDragging = signal<boolean>(false);
  readonly selectedPhotos = signal<SelectedLabelPhoto[]>([]);
  readonly selectedImagePreview = signal<string | null>(null);
  readonly selectedImageBlob = signal<Blob | null>(null);
  readonly selectedFileName = signal<string | null>(null);
  readonly compressedSize = signal<string | null>(null);
  readonly isUploading = signal<boolean>(false);
  readonly uploadProgress = signal<number>(0);
  readonly uploadStageText = signal<string>('Uploading image...');
  readonly uploadError = signal<string | null>(null);
  readonly canRetryUpload = signal<boolean>(false);
  readonly retryCountdown = signal<number>(0);
  private uploadSubscription: Subscription | null = null;
  private countdownTimer: ReturnType<typeof setInterval> | null = null;

  ngOnInit(): void {
    this.destroyRef.onDestroy(() => {
      this.cancelUpload();
      this.clearCountdown();
    });

    this.route?.queryParamMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        const productIdParam = params.get('productId')?.trim();
        if (productIdParam) {
          const parsedId = parseInt(productIdParam, 10);
          if (!Number.isNaN(parsedId) && parsedId > 0) {
            this.targetProductId.set(parsedId);
            this.targetProductName.set(params.get('productName')?.trim() || null);
          }
        }
      });
  }

  // Label Photo Mode Handlers
  triggerFileInput(): void {
    this.fileInput()?.nativeElement.click();
  }

  triggerCameraCapture(): void {
    this.cameraInput()?.nativeElement.click();
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length > 0) {
      this.processSelectedFiles(Array.from(input.files));
      input.value = '';
    }
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(true);
  }

  onDragLeave(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(false);
  }

  onFileDrop(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(false);
    if (event.dataTransfer?.files && event.dataTransfer.files.length > 0) {
      this.processSelectedFiles(Array.from(event.dataTransfer.files));
    }
  }

  async processSelectedFiles(files: File[]): Promise<void> {
    for (const file of files) {
      if (this.selectedPhotos().length >= MAX_LABEL_PHOTOS) {
        this.uploadError.set(`You can upload up to ${MAX_LABEL_PHOTOS} photos at once.`);
        break;
      }
      await this.processSelectedFile(file);
    }
  }

  async processSelectedFile(file: File): Promise<void> {
    this.uploadError.set(null);

    if (this.selectedPhotos().length >= MAX_LABEL_PHOTOS) {
      this.uploadError.set(`Maximum of ${MAX_LABEL_PHOTOS} photos reached.`);
      return;
    }

    if (!isValidImageType(file)) {
      this.uploadError.set('Unsupported image format. Please select JPEG, PNG, or WebP photos.');
      return;
    }

    try {
      const previewUrl = URL.createObjectURL(file);
      const compressed = await compressImage(file);
      const sizeKb = Math.round(compressed.size / 1024);

      if (compressed.size > MAX_IMAGE_SIZE_BYTES) {
        URL.revokeObjectURL(previewUrl);
        this.uploadError.set(`"${file.name}" is too large even after compression (exceeds 2 MB). Please take a closer photo.`);
        return;
      }

      const photo: SelectedLabelPhoto = {
        id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        fileName: file.name,
        previewUrl,
        blob: compressed,
        sizeLabel: `${sizeKb} KB`,
      };

      this.selectedPhotos.update((list) => [...list, photo]);
      this.syncPrimaryPhotoSignals();
    } catch {
      this.uploadError.set('Failed to process image file. Please try another photo.');
    }
  }

  removePhoto(id: string): void {
    const target = this.selectedPhotos().find((p) => p.id === id);
    if (target) {
      URL.revokeObjectURL(target.previewUrl);
    }
    this.selectedPhotos.update((list) => list.filter((p) => p.id !== id));
    this.syncPrimaryPhotoSignals();
  }

  clearSelectedImage(): void {
    this.selectedPhotos().forEach((p) => URL.revokeObjectURL(p.previewUrl));
    this.selectedPhotos.set([]);
    this.selectedImagePreview.set(null);
    this.selectedImageBlob.set(null);
    this.selectedFileName.set(null);
    this.compressedSize.set(null);
    this.uploadError.set(null);
    this.cancelUpload();
  }

  private syncPrimaryPhotoSignals(): void {
    const first = this.selectedPhotos()[0] ?? null;
    this.selectedImagePreview.set(first ? first.previewUrl : null);
    this.selectedImageBlob.set(first ? first.blob : null);
    this.selectedFileName.set(first ? first.fileName : null);
    this.compressedSize.set(first ? first.sizeLabel : null);
  }

  startImageUpload(): void {
    const photos = this.selectedPhotos();
    const blobs = photos.length > 0
      ? photos.map((p) => p.blob)
      : this.selectedImageBlob()
        ? [this.selectedImageBlob()!]
        : [];
    if (blobs.length === 0) return;

    this.isUploading.set(true);
    this.uploadProgress.set(10);
    this.uploadStageText.set(blobs.length > 1 ? `Uploading ${blobs.length} photos...` : 'Uploading image...');
    this.uploadError.set(null);
    this.canRetryUpload.set(false);

    const productId = this.targetProductId();

    if (productId) {
      this.uploadStageText.set(`Extracting & merging ${blobs.length} photo(s) into product...`);
      this.uploadSubscription = this.productsApi
        .supplementProductLabelImages(productId, blobs)
        .subscribe({
          next: (product) => {
            this.isUploading.set(false);
            this.toast.success('Updated product with label photo details');
            this.router.navigate(['/products', product.id]);
          },
          error: (err: unknown) => {
            this.handleUploadError(err);
          },
        });
    } else {
      // General Label upload flow (single or multi-photo)
      this.uploadSubscription = this.productsApi
        .uploadLabelImage(blobs.length === 1 ? blobs[0] : blobs)
        .subscribe({
          next: (event: UploadProgressEvent) => {
            if (event.type === 'PROGRESS') {
              this.uploadProgress.set(event.progressPercentage ?? 50);
              if (this.uploadProgress() >= 100) {
                this.uploadStageText.set(
                  blobs.length > 1
                    ? `Synthesizing ${blobs.length} label photos with AI...`
                    : 'Analyzing label text with AI...',
                );
              }
            } else if (event.type === 'RESPONSE' && event.product) {
              this.isUploading.set(false);
              this.handleProductSuccess(event.product, event.statusCode === 201);
            }
          },
          error: (err: unknown) => {
            this.handleUploadError(err);
          },
        });
    }
  }

  cancelUpload(): void {
    if (this.uploadSubscription) {
      this.uploadSubscription.unsubscribe();
      this.uploadSubscription = null;
    }
    this.isUploading.set(false);
    this.uploadProgress.set(0);
  }

  private handleUploadError(err: unknown): void {
    this.isUploading.set(false);
    this.canRetryUpload.set(true);

    if (err instanceof ApiError) {
      if (err.status === 429) {
        const wait = err.retryAfterSeconds ?? 30;
        this.startCountdown(wait);
        this.uploadError.set(`Rate limit reached: ${err.friendlyMessage}`);
      } else if (err.status === 502) {
        this.uploadError.set('Vision AI service timed out or is temporarily unavailable. Click Retry below.');
      } else if (err.status === 422) {
        const msg = err.friendlyMessage?.trim();
        this.uploadError.set(
          msg && msg.length > 0
            ? msg
            : 'Could not extract sufficient label details. Please capture a clearer, well-lit photo.',
        );
      } else {
        this.uploadError.set(err.friendlyMessage);
      }
    } else {
      this.uploadError.set('An unexpected error occurred during label processing.');
    }
  }

  private startCountdown(seconds: number): void {
    this.clearCountdown();
    this.retryCountdown.set(seconds);
    this.countdownTimer = setInterval(() => {
      this.retryCountdown.update((c) => {
        if (c <= 1) {
          this.clearCountdown();
          return 0;
        }
        return c - 1;
      });
    }, 1000);
  }

  private clearCountdown(): void {
    if (this.countdownTimer) {
      clearInterval(this.countdownTimer);
      this.countdownTimer = null;
    }
  }

  private handleProductSuccess(product: ProductResponse, isNew: boolean): void {
    if (isNew) {
      this.toast.success('Added new product to catalog');
    } else {
      this.toast.info('Found existing product in your catalog');
    }
    this.router.navigate(['/products', product.id]);
  }
}
