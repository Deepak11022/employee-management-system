import { apiClient } from './client';
import { Attendance, AttendanceStatus, MonthlyAttendanceSummary, PageResponse } from '../types';

export const attendanceApi = {
  async checkIn(remarks?: string, employeeId?: number): Promise<Attendance> {
    const { data } = await apiClient.post<Attendance>('/attendance/check-in', { remarks, employeeId }); return data;
  },
  async checkOut(remarks?: string, employeeId?: number): Promise<Attendance> {
    const { data } = await apiClient.post<Attendance>('/attendance/check-out', { remarks, employeeId }); return data;
  },
  async my(from?: string, to?: string): Promise<Attendance[]> {
    const { data } = await apiClient.get<Attendance[]>('/attendance/my', { params: { from, to } }); return data;
  },
  async myToday(): Promise<Attendance | null> { const { data } = await apiClient.get<Attendance | null>('/attendance/today'); return data; },
  async employee(employeeId: number, from?: string, to?: string): Promise<Attendance[]> {
    const { data } = await apiClient.get<Attendance[]>(`/attendance/employee/${employeeId}`, { params: { from, to } }); return data;
  },
  async list(query: {
    employeeId?: number; departmentId?: number; from?: string; to?: string; status?: AttendanceStatus; page?: number; size?: number;
  } = {}): Promise<PageResponse<Attendance>> { const { data } = await apiClient.get<PageResponse<Attendance>>('/attendance', { params: query }); return data; },
  async summary(employeeId?: number, year?: number, month?: number): Promise<MonthlyAttendanceSummary> {
    const { data } = await apiClient.get<MonthlyAttendanceSummary>('/attendance/summary', { params: { employeeId, year, month } }); return data;
  },
  async mark(payload: {
    employeeId: number; attendanceDate: string; checkInTime?: string | null; checkOutTime?: string | null;
    status: AttendanceStatus; remarks?: string;
  }): Promise<Attendance> { const { data } = await apiClient.post<Attendance>('/attendance', payload); return data; },
};
