import { apiClient } from './client';
import { AdminDashboard, EmployeeDashboard, HrDashboard } from '../types';

export const dashboardApi = {
  async admin(): Promise<AdminDashboard> { const { data } = await apiClient.get<AdminDashboard>('/dashboard/admin'); return data; },
  async hr(): Promise<HrDashboard> { const { data } = await apiClient.get<HrDashboard>('/dashboard/hr'); return data; },
  async employee(): Promise<EmployeeDashboard> { const { data } = await apiClient.get<EmployeeDashboard>('/dashboard/employee'); return data; },
};
