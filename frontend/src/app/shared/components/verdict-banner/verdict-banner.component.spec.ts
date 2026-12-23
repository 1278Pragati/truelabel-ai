import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { VerdictBannerComponent } from './verdict-banner.component';

describe('VerdictBannerComponent', () => {
  let fixture: ComponentFixture<VerdictBannerComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [VerdictBannerComponent],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(VerdictBannerComponent);
  });

  it('renders green Safe state when verdict is SAFE and confidence is HIGH', () => {
    fixture.componentRef.setInput('verdict', 'SAFE');
    fixture.componentRef.setInput('confidence', 'HIGH');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('SAFE');
    expect(el.textContent).toContain('Safe for your profile');
    expect(el.querySelector('.bg-green-50')).toBeTruthy();

    const badge = el.querySelector('[data-testid="confidence-badge"]');
    expect(badge).toBeTruthy();
    expect(badge?.textContent).toContain('High Confidence');
    expect(badge?.className).toContain('bg-green-100');
  });

  it('never shows green Safe state when confidence is LOW, falling back to DATA_GAP and amber styling', () => {
    fixture.componentRef.setInput('verdict', 'SAFE');
    fixture.componentRef.setInput('confidence', 'LOW');
    fixture.componentRef.setInput('dataGaps', ['Ingredients list is missing']);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    // Must NOT have green styling or safe label
    expect(el.querySelector('.bg-green-50')).toBeNull();
    expect(el.textContent).not.toContain('Safe for your profile');

    // Must show amber DATA_GAP visuals
    expect(el.querySelector('.bg-amber-50')).toBeTruthy();
    expect(el.textContent).toContain('DATA_GAP');
    expect(el.textContent).toContain('Not enough data to confirm');

    const badge = el.querySelector('[data-testid="confidence-badge"]');
    expect(badge).toBeTruthy();
    expect(badge?.textContent).toContain('Low Confidence');
    expect(badge?.className).toContain('bg-red-100');
  });

  it('renders DATA_GAP verdict directly and never renders Safe', () => {
    fixture.componentRef.setInput('verdict', 'DATA_GAP');
    fixture.componentRef.setInput('confidence', 'MEDIUM');
    fixture.componentRef.setInput('dataGaps', ['Nutritional table unreadable']);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.bg-green-50')).toBeNull();
    expect(el.textContent).not.toContain('Safe for your profile');
    expect(el.querySelector('.bg-amber-50')).toBeTruthy();
    expect(el.textContent).toContain('DATA_GAP');
    expect(el.textContent).toContain('Not enough data to confirm');
  });

  it('renders CAUTION verdict and MEDIUM confidence badge properly', () => {
    fixture.componentRef.setInput('verdict', 'CAUTION');
    fixture.componentRef.setInput('confidence', 'MEDIUM');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('CAUTION');
    expect(el.textContent).toContain('Caution advised');

    const badge = el.querySelector('[data-testid="confidence-badge"]');
    expect(badge).toBeTruthy();
    expect(badge?.textContent).toContain('Medium Confidence');
  });

  it('toggles detailed reasons and data gaps when expanded', () => {
    fixture.componentRef.setInput('verdict', 'CAUTION');
    fixture.componentRef.setInput('confidence', 'LOW');
    fixture.componentRef.setInput('reasons', [
      { type: 'DATA_GAP', severity: 'CAUTION', message: 'Ingredients list missing' },
    ]);
    fixture.componentRef.setInput('dataGaps', ['Ingredients list is missing']);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const button = el.querySelector('button');
    expect(button).toBeTruthy();
    expect(button?.textContent).toContain('View details');

    // Expand
    button?.click();
    fixture.detectChanges();

    expect(button?.textContent).toContain('Hide details');
    expect(el.textContent).toContain('Detailed Reasons');
    expect(el.textContent).toContain('Identified Data Gaps');
    expect(el.textContent).toContain('Ingredients list missing');
  });
});
