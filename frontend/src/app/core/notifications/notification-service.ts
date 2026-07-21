import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { Receipt } from './notification';
import { Page } from '../accounts/account';

@Service()
export class NotificationService {
  #http = inject(HttpClient);

  getNotifications(params?: { accountId?: string; status?: string; page?: number; size?: number }) {
    return this.#http.get<Page<Receipt>>('/api/notifications', { params: params as any });
  }

  getNotification(id: string) {
    return this.#http.get<Receipt>(`/api/notifications/${id}`);
  }
}
