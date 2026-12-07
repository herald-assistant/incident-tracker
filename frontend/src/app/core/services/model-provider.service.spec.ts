import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ModelProviderService } from './model-provider.service';

describe('ModelProviderService', () => {
  let service: ModelProviderService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });

    service = TestBed.inject(ModelProviderService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('should load fine-grained PAT status', () => {
    let configured = false;

    service.getStatus().subscribe((status) => {
      configured = status.configured;
    });

    const request = http.expectOne('/api/analysis/ai/provider');
    expect(request.request.method).toBe('GET');
    request.flush({
      configured: true,
      settingsUrl: '/workspace-settings'
    });

    expect(configured).toBe(true);
  });
});
