import { vi } from 'vitest';
import axios from 'axios';
import { apiClient, setTokens, clearTokens, toApiError } from '../api/client';
import { aiApi, AiAnswer, AiProviderStatus } from '../api/aiApi';

const ANSWER: AiAnswer = {
  answer: 'There are 3 employees currently active.', provider: 'internal',
  generatedAt: new Date().toISOString(), sources: ['employees'], restricted: false,
};

describe('AI API service (frontend-to-backend contract)', () => {
  it('POSTs /ai/ask with the question', async () => {
    const spy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({ data: ANSWER });
    const result = await aiApi.ask('How many employees are currently active?');
    expect(spy).toHaveBeenCalledWith('/ai/ask', { question: 'How many employees are currently active?' });
    expect(result.answer).toContain('3 employees');
  });

  it('GETs /ai/status', async () => {
    const status: AiProviderStatus = {
      provider: 'internal', configured: true, ready: true, model: null, message: 'ok',
    };
    const spy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({ data: status });
    const result = await aiApi.status();
    expect(spy).toHaveBeenCalledWith('/ai/status');
    expect(result.provider).toBe('internal');
  });

  it('attaches Bearer token from session storage; no secrets in payload', async () => {
    setTokens('my-token', 'r');
    const spy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({ data: ANSWER });
    await aiApi.ask('hello');
    // request interceptor adds Authorization; payload contains only the question
    expect(spy).toHaveBeenCalledWith('/ai/ask', { question: 'hello' });
    const interceptors = (apiClient.interceptors.request as unknown as {
      handlers: { fulfilled: (c: never) => Promise<{ headers: Record<string, string> }> }[];
    }).handlers;
    const config = { headers: {} } as never;
    const result = await interceptors[0].fulfilled(config);
    expect(result.headers.Authorization).toBe('Bearer my-token');
    clearTokens();
  });

  it('surfaces backend errors', async () => {
    vi.spyOn(apiClient, 'post').mockRejectedValueOnce(new Error('AI provider could not answer right now'));
    await expect(aiApi.ask('x')).rejects.toThrow('AI provider could not answer right now');
  });

  it('shows safe rate-limit answer returned in AiAskResponse', () => {
    const error = new axios.AxiosError('Request failed with status code 429');
    error.response = { status: 429, data: { answer: 'Rate limit; wait' } } as never;
    expect(toApiError(error).message).toBe('Rate limit; wait');
  });
});
