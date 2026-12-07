import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { ModelProviderStatus } from '../models/analysis.models';

@Injectable({
  providedIn: 'root'
})
export class ModelProviderService {
  private readonly http = inject(HttpClient);

  getStatus(): Observable<ModelProviderStatus> {
    return this.http.get<ModelProviderStatus>('/api/analysis/ai/provider');
  }

  openSettings(): void {
    window.location.assign('/workspace-settings');
  }
}
