import { components } from '../../api/generated/schema';
import { DietPreference } from '../constants/allergens.constant';

export type UserResponse = components['schemas']['UserResponse'] & {
  authProvider?: string;
  hasPassword?: boolean;
};
export type AuthResponse = components['schemas']['AuthResponse'];
export type RegisterRequest = components['schemas']['RegisterRequest'];
export type LoginRequest = components['schemas']['LoginRequest'];
export type RefreshTokenRequest = components['schemas']['RefreshTokenRequest'];

export interface GoogleLoginRequest {
  idToken: string;
}

export interface AuthProvidersResponse {
  googleEnabled: boolean;
  googleClientId: string | null;
}
export interface ScanResponse {
  scanId: number;
  productId: number;
  productName: string;
  barcode?: string | null;
  source: 'IMAGE' | 'BARCODE' | 'URL';
  scannedAt: string;
}

export type PageResponseScanResponse = components['schemas']['PageResponse'] & {
  content?: ScanResponse[];
};
export type UserProfileRequest = Omit<
  components['schemas']['UserProfileRequest'],
  'maxSugarGPer100g' | 'maxSodiumMgPer100g' | 'maxSatFatGPer100g' | 'conditions' | 'dietPreference'
> & {
  dietPreference?: DietPreference;
  conditions?: ('DIABETES' | 'HYPERTENSION' | 'HIGH_CHOLESTEROL')[];
  maxSugarGPer100g?: number | null;
  maxSodiumMgPer100g?: number | null;
  maxSatFatGPer100g?: number | null;
};
export type UserProfileResponse = Omit<
  components['schemas']['UserProfileResponse'],
  'dietPreference'
> & {
  dietPreference?: DietPreference;
};

export type Role = UserResponse['role'];

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface DeleteAccountRequest {
  password: string;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface ResetPasswordRequest {
  token: string;
  newPassword: string;
}

export interface VerifyEmailRequest {
  token: string;
}

export interface UserDataExportResponse {
  account: UserResponse;
  profile: UserProfileResponse | null;
  scans: ScanResponse[];
}
