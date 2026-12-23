import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AppConfigService } from '../core/config/app-config.service';
import {
  ChangePasswordRequest,
  DeleteAccountRequest,
  PageResponseScanResponse,
  UserDataExportResponse,
  UserProfileRequest,
  UserProfileResponse,
  UserResponse,
} from '../core/models/user.model';

@Injectable({
  providedIn: 'root',
})
export class UsersApiService {
  private readonly http = inject(HttpClient);
  private readonly configService = inject(AppConfigService);

  private get baseUrl(): string {
    return `${this.configService.apiBaseUrl}/api/v1/users`;
  }

  getCurrentUser(): Observable<UserResponse> {
    return this.http.get<UserResponse>(`${this.baseUrl}/me`);
  }

  getUserProfile(): Observable<UserProfileResponse> {
    return this.http.get<UserProfileResponse>(`${this.baseUrl}/me/profile`);
  }

  updateUserProfile(payload: UserProfileRequest): Observable<UserProfileResponse> {
    return this.http.put<UserProfileResponse>(`${this.baseUrl}/me/profile`, payload);
  }

  getUserScans(page = 0, size = 20): Observable<PageResponseScanResponse> {
    const params = new HttpParams().set('page', page.toString()).set('size', size.toString());
    return this.http.get<PageResponseScanResponse>(`${this.baseUrl}/me/scans`, { params });
  }

  deleteScan(scanId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/me/scans/${scanId}`);
  }

  clearScanHistory(): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/me/scans`);
  }

  changePassword(payload: ChangePasswordRequest): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.baseUrl}/me/password`, payload);
  }

  exportUserData(): Observable<UserDataExportResponse> {
    return this.http.get<UserDataExportResponse>(`${this.baseUrl}/me/export`);
  }

  deleteAccount(payload: DeleteAccountRequest): Observable<void> {
    return this.http.request<void>('delete', `${this.baseUrl}/me`, { body: payload });
  }
}
