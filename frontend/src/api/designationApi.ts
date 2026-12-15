import { apiClient } from './client';

export interface Designation { id: number; name: string; active: boolean; }

export const designationApi = {
  async list(): Promise<Designation[]> {
    const { data } = await apiClient.get<Designation[]>('/designations');
    return data;
  },
};
