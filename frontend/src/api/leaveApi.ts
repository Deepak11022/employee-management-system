import { apiClient } from './client';
import { LeaveBalance, LeaveRequest, LeaveStatus, LeaveType, PageResponse } from '../types';

export const leaveApi = {
  async types(): Promise<LeaveType[]> { const { data } = await apiClient.get<LeaveType[]>('/leaves/types'); return data; },
  async apply(payload: { leaveTypeId: number; startDate: string; endDate: string; reason?: string; employeeId?: number }): Promise<LeaveRequest> {
    const { data } = await apiClient.post<LeaveRequest>('/leaves', payload); return data;
  },
  async my(): Promise<LeaveRequest[]> { const { data } = await apiClient.get<LeaveRequest[]>('/leaves/my'); return data; },
  async list(query: {
    employeeId?: number; leaveTypeId?: number; status?: LeaveStatus; departmentId?: number;
    from?: string; to?: string; page?: number; size?: number;
  } = {}): Promise<PageResponse<LeaveRequest>> { const { data } = await apiClient.get<PageResponse<LeaveRequest>>('/leaves', { params: query }); return data; },
  async balance(year?: number, employeeId?: number): Promise<LeaveBalance[]> {
    const { data } = await apiClient.get<LeaveBalance[]>('/leaves/balance', { params: { year, employeeId } }); return data;
  },
  async approve(id: number, remarks?: string): Promise<LeaveRequest> {
    const { data } = await apiClient.put<LeaveRequest>(`/leaves/${id}/approve`, { remarks }); return data;
  },
  async reject(id: number, remarks?: string): Promise<LeaveRequest> {
    const { data } = await apiClient.put<LeaveRequest>(`/leaves/${id}/reject`, { remarks }); return data;
  },
  async cancel(id: number): Promise<LeaveRequest> { const { data } = await apiClient.put<LeaveRequest>(`/leaves/${id}/cancel`); return data; },
};
