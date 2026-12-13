import { apiClient } from './client';
import { API_V1, getAccessToken } from './client';
import { ReportTable } from '../types';

export type ReportFormat = 'json' | 'csv' | 'excel';

export const reportApi = {
  async employees(query: Record<string, string | number | undefined> = {}): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/employees', { params: query }); return data;
  },
  async departmentWise(): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/employees/department-wise'); return data;
  },
  async employeeStatus(): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/employees/status'); return data;
  },
  async attendance(query: Record<string, string | number | undefined> = {}): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/attendance', { params: query }); return data;
  },
  async monthlyAttendance(query: Record<string, string | number | undefined> = {}): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/attendance/monthly', { params: query }); return data;
  },
  async leaves(query: Record<string, string | number | undefined> = {}): Promise<ReportTable> {
    const { data } = await apiClient.get<ReportTable>('/reports/leaves', { params: query }); return data;
  },
  /** Build an authenticated download URL triggered by an anchor; we fetch + blob to keep Bearer token. */
  async download(endpoint: string, query: Record<string, string | number | undefined>, format: 'csv' | 'excel', filename: string): Promise<void> {
    const params = new URLSearchParams();
    for (const [k, v] of Object.entries(query)) if (v !== undefined && v !== null && v !== '') params.set(k, String(v));
    params.set('format', format);
    const token = getAccessToken();
    const response = await fetch(`${API_V1}${endpoint}?${params.toString()}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
    if (!response.ok) throw new Error(`Export failed: ${response.status}`);
    const blob = await response.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url; a.download = filename;
    document.body.appendChild(a); a.click(); a.remove();
    URL.revokeObjectURL(url);
  },
};
