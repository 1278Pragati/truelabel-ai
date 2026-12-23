import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { describe, expect, it } from 'vitest';
import { PrivacyComponent } from './privacy.component';
import { AuthService } from '../../core/services/auth.service';

describe('PrivacyComponent', () => {
  it('should render privacy notice, cookie disclosure, and data rights sections', async () => {
    await TestBed.configureTestingModule({
      imports: [PrivacyComponent],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: { isAuthenticated: signal(false) },
        },
      ],
    }).compileComponents();

    const fixture: ComponentFixture<PrivacyComponent> = TestBed.createComponent(PrivacyComponent);
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent || '';
    expect(text).toContain('Privacy Notice & Terms of Use');
    expect(text).toContain('Strictly Necessary Cookies');
    expect(text).toContain('Informational & Non-Medical Disclaimer');
  });
});
