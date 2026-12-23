import { TestBed } from '@angular/core/testing';
import { AppConfigService } from './app-config.service';

describe('AppConfigService', () => {
  let service: AppConfigService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [AppConfigService],
    });
    service = TestBed.inject(AppConfigService);
  });

  it('should initialize with default apiBaseUrl', () => {
    expect(service.apiBaseUrl).toBe('http://localhost:8080');
    expect(service.config().apiBaseUrl).toBe('http://localhost:8080');
  });

  it('should update config when valid url is loaded', () => {
    service.loadConfig({ apiBaseUrl: 'https://api.truelabel.ai' });
    expect(service.apiBaseUrl).toBe('https://api.truelabel.ai');
  });

  it('should fall back to default when loaded config is null or empty', () => {
    service.loadConfig(null);
    expect(service.apiBaseUrl).toBe('http://localhost:8080');

    service.loadConfig({ apiBaseUrl: '   ' });
    expect(service.apiBaseUrl).toBe('http://localhost:8080');
  });
});
