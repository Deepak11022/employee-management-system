import { vi } from 'vitest';
import { clearTokens, getAccessToken, setTokens } from '../api/client';
import { authApi } from '../api/authApi';
import { apiClient } from '../api/client';

describe('authentication', () => {
  it('logout revokes + clears tokens even if server call fails', async () => {
    setTokens('a', 'r');
    vi.spyOn(apiClient, 'post').mockRejectedValueOnce(new Error('network'));
    await authApi.logout();
    expect(getAccessToken()).toBeNull();
    expect(localStorage.getItem('ems.refreshToken')).toBeNull();
  });

  it('logout sends refresh token for revocation', async () => {
    setTokens('a', 'r');
    const spy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({ data: {} });
    await authApi.logout();
    expect(spy).toHaveBeenCalledWith('/auth/logout', { refreshToken: 'r' });
    clearTokens();
  });
});
