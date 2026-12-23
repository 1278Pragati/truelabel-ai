import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { ScannerService } from './scanner.service';

describe('ScannerService', () => {
  let service: ScannerService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [ScannerService],
    });
    service = TestBed.inject(ScannerService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should initialize with inactive camera state', () => {
    expect(service.isCameraActive()).toBe(false);
    expect(service.isCameraStarting()).toBe(false);
    expect(service.cameraError()).toBeNull();
  });

  it('should reset signals when stopCamera is called', () => {
    service.stopCamera();
    expect(service.isCameraActive()).toBe(false);
    expect(service.isCameraStarting()).toBe(false);
  });
});
