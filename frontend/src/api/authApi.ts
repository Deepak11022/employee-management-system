import { apiClient, clearTokens, setTokens } from './client';
import { AuthResponse, UserDto } from '../types';

export interface RegistrationPayload {
  firstName: string;
  lastName: string;
  email: string;
  phoneNumber: string;
  password: string;
  confirmPassword: string;
  setupToken: string;
}

export interface SignupPayload {
  firstName: string;
  lastName: string;
  email: string;
  password: string;
  designation: string;
  joiningDate: string;
  employmentType: 'FULL_TIME' | 'PART_TIME' | 'CONTRACT' | 'INTERN' | 'TEMPORARY' | 'CONSULTANT';
}

export const authApi = {
  async register(payload: RegistrationPayload): Promise<void> {
    await apiClient.post('/auth/register', payload);
  },

  async signup(payload: SignupPayload): Promise<void> {
    await apiClient.post('/auth/signup', payload);
  },

  async login(email: string, password: string): Promise<AuthResponse> {
    const { data } = await apiClient.post<AuthResponse>('/auth/login', { email, password });
    setTokens(data.accessToken, data.refreshToken);
    return data;
  },
  async logout(): Promise<void> {
    const refreshToken = localStorage.getItem('ems.refreshToken');
    try { await apiClient.post('/auth/logout', { refreshToken }); } catch { /* logout is best-effort */ }
    clearTokens();
  },
  async me(): Promise<UserDto> { const { data } = await apiClient.get<UserDto>('/auth/me'); return data; },
};
