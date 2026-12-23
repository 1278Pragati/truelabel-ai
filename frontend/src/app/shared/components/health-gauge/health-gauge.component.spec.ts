import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, expect, it, beforeEach } from 'vitest';
import { HealthGaugeComponent } from './health-gauge.component';

describe('HealthGaugeComponent', () => {
  let fixture: ComponentFixture<HealthGaugeComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HealthGaugeComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(HealthGaugeComponent);
  });

  it('renders numeric score and appropriate rating text when score is present', () => {
    fixture.componentRef.setInput('score', 85);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('85');
    expect(el.textContent).toContain('Excellent Nutrition');
  });

  it('shows "Insufficient data" when score is null', () => {
    fixture.componentRef.setInput('score', null);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('--');
    expect(el.textContent).toContain('Insufficient data');
  });

  it('renders confidence badge when confidence is provided', () => {
    fixture.componentRef.setInput('score', 75);
    fixture.componentRef.setInput('confidence', 'HIGH');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const badge = el.querySelector('[data-testid="confidence-badge"]');
    expect(badge).toBeTruthy();
    expect(badge?.textContent).toContain('HIGH');
  });

  it('renders confidence badge and tooltip with missingNutrients when confidence is LOW and nutrients are missing', () => {
    fixture.componentRef.setInput('score', null);
    fixture.componentRef.setInput('confidence', 'LOW');
    fixture.componentRef.setInput('missingNutrients', ['fibre', 'sodium', 'saturated fat']);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Insufficient data');

    const badge = el.querySelector('[data-testid="confidence-badge"]');
    expect(badge).toBeTruthy();
    expect(badge?.textContent).toContain('LOW');

    const tooltip = el.querySelector('[data-testid="missing-nutrients-tooltip"]');
    expect(tooltip).toBeTruthy();
    expect(tooltip?.textContent).toContain('Missing nutrients: fibre, sodium, saturated fat');
  });
});
