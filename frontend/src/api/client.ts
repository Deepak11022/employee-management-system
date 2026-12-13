import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

export const API_BASE_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';
export const API_V1 = `${API_BASE_URL.replace(/\/$/, '')}/api/v1`;

const ACCESS_TOKEN_KEY = 'ems.accessToken';
const REFRESH_TOKEN_KEY = 'ems.refreshToken';

export function getAccessToken(): string | null { return localStorage.getItem(ACCESS_TOKEN_KEY); }
export function getRefreshToken(): string | null { return localStorage.getItem(REFRESH_TOKEN_KEY); }
export function setTokens(accessToken: string, refreshToken: string): void {
  localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
  localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
}
export function clearTokens(): void {
  localStorage.removeItem(ACCESS_TOKEN_KEY);
  localStorage.removeItem(REFRESH_TOKEN_KEY);
}

export const apiClient = axios.create({
  baseURL: API_V1,
  timeout: 30_000,
  headers: { 'Content-Type': 'application/json' },
});

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getAccessToken();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

let refreshInFlight: Promise<string | null> | null = null;

async function attemptSilentRefresh(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return null;
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const { data } = await axios.post(`${API_V1}/auth/refresh`, { refreshToken });
        setTokens(data.accessToken, data.refreshToken);
        return data.accessToken as string;
      } catch {
        clearTokens();
        return null;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

interface RetriableConfig extends InternalAxiosRequestConfig { _retry?: boolean }

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    if (status === 401 && original && !original._retry && !original.url?.includes('/auth/login')
        && !original.url?.includes('/auth/refresh')) {
      original._retry = true;
      const newToken = await attemptSilentRefresh();
      if (newToken) {
        original.headers.Authorization = `Bearer ${newToken}`;
        return apiClient(original);
      }
      clearTokens();
      // Session expired / invalid: send user to login, preserving return path
      if (!window.location.pathname.startsWith('/login')) {
        const redirect = encodeURIComponent(window.location.pathname + window.location.search);
        window.location.assign(`/login?sessionExpired=true&redirect=${redirect}`);
      }
    }
    return Promise.reject(error);
  }
);

export interface ApiErrorInfo { status: number | null; message: string; details?: { field: string; message: string }[] }

export function toApiError(error: unknown): ApiErrorInfo {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as {
      message?: string; answer?: string; details?: { field: string; message: string }[]; error?: string
    } | undefined;
    return {
      status: error.response?.status ?? null,
      message: data?.message ?? data?.answer ?? error.message ?? 'An error occurred',
      details: data?.details?.map((d) => ({ field: d.field, message: d.message })),
    };
  }
  return { status: null, message: error instanceof Error ? error.message : 'An error occurred' };
}
