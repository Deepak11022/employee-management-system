import { apiClient } from './client';
import { Department, DepartmentStats, Employee } from '../types';

export const departmentApi = {
  async list(): Promise<Department[]> { const { data } = await apiClient.get<Department[]>('/departments'); return data; },
  async get(id: number): Promise<Department> { const { data } = await apiClient.get<Department>(`/departments/${id}`); return data; },
  async create(payload: { name: string; code: string; description?: string; headEmployeeId?: number | null }): Promise<Department> {
    const { data } = await apiClient.post<Department>('/departments', payload); return data;
  },
  async update(id: number, payload: { name: string; code: string; description?: string; headEmployeeId?: number | null }): Promise<Department> {
    const { data } = await apiClient.put<Department>(`/departments/${id}`, payload); return data;
  },
  async remove(id: number, reassignToDepartmentId?: number): Promise<void> {
    await apiClient.delete(`/departments/${id}`, { params: { reassignToDepartmentId } });
  },
  async employees(id: number): Promise<Employee[]> { const { data } = await apiClient.get<Employee[]>(`/departments/${id}/employees`); return data; },
  async assignEmployees(id: number, employeeIds: number[]): Promise<void> { await apiClient.put(`/departments/${id}/employees`, { employeeIds }); },
  async assignHead(id: number, headEmployeeId: number | null): Promise<Department> {
    const { data } = await apiClient.put<Department>(`/departments/${id}/head`, { headEmployeeId }); return data;
  },
  async stats(): Promise<DepartmentStats[]> { const { data } = await apiClient.get<DepartmentStats[]>('/departments/stats'); return data; },
};
