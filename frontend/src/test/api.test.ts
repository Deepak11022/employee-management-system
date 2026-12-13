import { vi } from 'vitest';
import { apiClient, clearTokens, getAccessToken, setTokens } from '../api/client';
import { authApi } from '../api/authApi';
import { employeeApi } from '../api/employeeApi';

describe('API service layer', () => {
  it('token storage set/clear', () => {
    clearTokens(); expect(getAccessToken()).toBeNull();
    setTokens('a', 'r'); expect(getAccessToken()).toBe('a');
    clearTokens(); expect(getAccessToken()).toBeNull();
  });

  it('login stores returned tokens', async () => {
    const payload = { accessToken: 'at', refreshToken: 'rt', tokenType: 'Bearer', expiresInSeconds: 900, user: {} };
    vi.spyOn(apiClient, 'post').mockResolvedValueOnce({ data: payload });
    await authApi.login('a@b.c', 'x');
    expect(getAccessToken()).toBe('at');
    expect(localStorage.getItem('ems.refreshToken')).toBe('rt');
    clearTokens();
  });

  it('request interceptor attaches Bearer token', async () => {
    setTokens('my-token', 'r');
    const config = { headers: {} } as never as { headers: Record<string, string> };
    // invoke registered request interceptor
    const interceptors = (apiClient.interceptors.request as unknown as { handlers: { fulfilled: (c: never) => Promise<{ headers: Record<string, string> }> }[] }).handlers;
    const result = await interceptors[0].fulfilled(config as never);
    expect(result.headers.Authorization).toBe('Bearer my-token');
    clearTokens();
  });

  it('employee api maps query params', async () => {
    const spy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({ data: { content: [], totalElements: 0 } });
    await employeeApi.list({ search: 'ada', page: 1, size: 10, employmentStatus: 'ACTIVE' });
    expect(spy).toHaveBeenCalledWith('/employees', { params: expect.objectContaining({ search: 'ada', page: 1, size: 10, employmentStatus: 'ACTIVE' }) });
  });
});
