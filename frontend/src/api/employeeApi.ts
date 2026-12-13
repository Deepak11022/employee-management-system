import { apiClient } from './client';
import { Employee, EmploymentStatus, PageResponse } from '../types';

export interface EmployeeQuery {
  search?: string; departmentId?: number | null; employmentStatus?: EmploymentStatus | null;
  page?: number; size?: number; sort?: string; direction?: 'asc' | 'desc';
}

export type EmployeePayload = Omit<Employee, 'id' | 'employeeCode' | 'createdAt' | 'updatedAt' | 'userId'
  | 'departmentName' | 'managerName'> & { employeeCode?: string; password?: string };

export const employeeApi = {
  async list(query: EmployeeQuery = {}): Promise<PageResponse<Employee>> {
    const { data } = await apiClient.get<PageResponse<Employee>>('/employees', { params: query });
    return data;
  },
  async get(id: number): Promise<Employee> { const { data } = await apiClient.get<Employee>(`/employees/${id}`); return data; },
  async me(): Promise<Employee> { const { data } = await apiClient.get<Employee>('/employees/me'); return data; },
  async create(payload: EmployeePayload): Promise<Employee> {
    const { data } = await apiClient.post<Employee>('/employees', payload); return data;
  },
  async update(id: number, payload: Omit<EmployeePayload, 'password'>): Promise<Employee> {
    const { data } = await apiClient.put<Employee>(`/employees/${id}`, payload); return data;
  },
  async remove(id: number): Promise<void> { await apiClient.delete(`/employees/${id}`); },
  async generateCode(): Promise<string> {
    const { data } = await apiClient.post<{ employeeCode: string }>('/employees/generate-code'); return data.employeeCode;
  },
};
