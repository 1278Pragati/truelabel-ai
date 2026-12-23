import { Injectable, signal } from '@angular/core';
import { BrowserMultiFormatReader, IScannerControls } from '@zxing/browser';
import { isValidBarcode } from '../utils/barcode-validator.util';

interface BarcodeDetectorLike {
  detect(image: ImageBitmapSource): Promise<{ rawValue: string }[]>;
}

declare global {
  interface Window {
    BarcodeDetector?: {
      new (options?: { formats: string[] }): BarcodeDetectorLike;
      getSupportedFormats?(): Promise<string[]>;
    };
  }
}

@Injectable({
  providedIn: 'root',
})
export class ScannerService {
  readonly isCameraStarting = signal<boolean>(false);
  readonly isCameraActive = signal<boolean>(false);
  readonly cameraError = signal<string | null>(null);

  private lastScannedCode: string | null = null;
  private cameraStream: MediaStream | null = null;
  private zxingControls: IScannerControls | null = null;

  async startCamera(video: HTMLVideoElement, onScan: (code: string) => void): Promise<void> {
    this.stopCamera(video);
    this.cameraError.set(null);
    this.isCameraStarting.set(true);

    if (typeof window !== 'undefined' && !window.isSecureContext && window.location.hostname !== 'localhost') {
      this.isCameraStarting.set(false);
      this.cameraError.set('Camera requires a secure context (HTTPS). Please use manual entry.');
      return;
    }

    if (!navigator.mediaDevices?.getUserMedia) {
      this.isCameraStarting.set(false);
      this.cameraError.set('Camera API is not supported on this browser. Please use manual entry.');
      return;
    }

    try {
      // 1. Try native BarcodeDetector API if available
      if (typeof window.BarcodeDetector === 'function') {
        const stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: 'environment' } },
        });
        this.cameraStream = stream;
        video.srcObject = stream;
        await video.play();
        this.isCameraActive.set(true);
        this.isCameraStarting.set(false);
        this.runNativeBarcodeLoop(video, onScan);
        return;
      }

      // 2. Fallback to @zxing/browser
      const codeReader = new BrowserMultiFormatReader();
      this.zxingControls = await codeReader.decodeFromConstraints(
        { video: { facingMode: { ideal: 'environment' } } },
        video,
        (result) => {
          if (result) {
            const code = result.getText();
            if (code && code !== this.lastScannedCode) {
              const trimmed = code.trim();
              if (isValidBarcode(trimmed)) {
                this.lastScannedCode = trimmed;
                this.stopCamera(video);
                onScan(trimmed);
              }
            }
          }
        },
      );

      this.isCameraActive.set(true);
      this.isCameraStarting.set(false);
    } catch (err: unknown) {
      this.isCameraStarting.set(false);
      this.isCameraActive.set(false);
      const message = err instanceof Error ? err.message : String(err);
      if (message.includes('Permission') || message.includes('denied')) {
        this.cameraError.set('Camera permission was denied. Allow camera access or enter barcode manually.');
      } else if (message.includes('NotFound') || message.includes('device')) {
        this.cameraError.set('No rear camera device detected on this device.');
      } else {
        this.cameraError.set(`Camera unavailable: ${message}`);
      }
    }
  }

  private runNativeBarcodeLoop(video: HTMLVideoElement, onScan: (code: string) => void): void {
    if (!window.BarcodeDetector) return;
    const detector = new window.BarcodeDetector({
      formats: ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'itf', 'qr_code'],
    });

    const checkFrame = async () => {
      if (!this.isCameraActive() || !this.cameraStream) return;
      try {
        if (video.readyState >= 2) {
          const barcodes = await detector.detect(video);
          if (barcodes.length > 0 && barcodes[0].rawValue) {
            const code = barcodes[0].rawValue;
            if (code && code !== this.lastScannedCode) {
              const trimmed = code.trim();
              if (isValidBarcode(trimmed)) {
                this.lastScannedCode = trimmed;
                this.stopCamera(video);
                onScan(trimmed);
                return;
              }
            }
          }
        }
      } catch {
        // Frame processing glitch
      }
      if (this.isCameraActive()) {
        requestAnimationFrame(checkFrame);
      }
    };

    requestAnimationFrame(checkFrame);
  }

  stopCamera(video?: HTMLVideoElement): void {
    if (this.cameraStream) {
      this.cameraStream.getTracks().forEach((track) => track.stop());
      this.cameraStream = null;
    }
    if (this.zxingControls) {
      this.zxingControls.stop();
      this.zxingControls = null;
    }
    if (video) {
      video.srcObject = null;
    }
    this.isCameraActive.set(false);
    this.isCameraStarting.set(false);
  }
}
