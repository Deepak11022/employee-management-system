import { apiClient } from './client';

export interface AiAnswer {
  answer: string;
  provider: string;
  generatedAt: string;
  sources: string[];
  restricted: boolean;
}

export interface AiProviderStatus {
  provider: string;   // none | internal | gemini
  configured: boolean;
  ready: boolean;
  model: string | null;
  message: string;    // human-readable, never contains secrets
}

export const aiApi = {
  async ask(question: string): Promise<AiAnswer> {
    const { data } = await apiClient.post<AiAnswer>('/ai/ask', { question }); return data;
  },

  async status(): Promise<AiProviderStatus> {
    const { data } = await apiClient.get<AiProviderStatus>('/ai/status'); return data;
  },
};
