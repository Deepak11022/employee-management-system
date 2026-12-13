import { apiClient } from './client';
import { Notification, PageResponse } from '../types';

export const notificationApi = {
  async list(unreadOnly = false, page = 0, size = 20): Promise<PageResponse<Notification>> {
    const { data } = await apiClient.get<PageResponse<Notification>>('/notifications', { params: { unreadOnly, page, size } }); return data;
  },
  async unreadCount(): Promise<number> {
    const { data } = await apiClient.get<{ count: number }>('/notifications/unread-count'); return data.count;
  },
  async markRead(id: number): Promise<void> { await apiClient.put(`/notifications/${id}/read`); },
  async markAllRead(): Promise<void> { await apiClient.put('/notifications/read-all'); },
};
