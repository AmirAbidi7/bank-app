import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { CashOperation, Page } from '../accounts/account';
import { AdminAccount, AdminAccountFilters, AdminTransfer, AdminTransferFilters } from './admin';

@Service()
export class AdminService {
  #http = inject(HttpClient);

  getAccounts(filters: AdminAccountFilters = {}) {
    const params: Record<string, string> = {};
    if (filters.status) params['status'] = filters.status;
    if (filters.q) params['q'] = filters.q;
    if (filters.page) params['page'] = String(filters.page);
    if (filters.size) params['size'] = String(filters.size);
    return this.#http.get<Page<AdminAccount>>('/api/admin/accounts', { params });
  }

  getAccount(id: string) {
    return this.#http.get<AdminAccount>(`/api/admin/accounts/${id}`);
  }

  getCashOperations(accountId: string, page = 0, size = 20) {
    const params: Record<string, string | number> = { page, size };
    return this.#http.get<Page<CashOperation>>(`/api/admin/accounts/${accountId}/cash-operations`, {
      params,
    });
  }

  getTransfers(filters: AdminTransferFilters = {}) {
    const params: Record<string, string> = {};
    if (filters.accountId) params['accountId'] = filters.accountId;
    if (filters.status) params['status'] = filters.status;
    if (filters.page) params['page'] = String(filters.page);
    if (filters.size) params['size'] = String(filters.size);
    return this.#http.get<Page<AdminTransfer>>('/api/admin/transfers', { params });
  }

  clearReview(id: string) {
    return this.#http.post<AdminAccount>(`/api/admin/accounts/${id}/clear-review`, {});
  }

  freeze(id: string) {
    return this.#http.post<AdminAccount>(`/api/admin/accounts/${id}/freeze`, {});
  }

  unfreeze(id: string) {
    return this.#http.post<AdminAccount>(`/api/admin/accounts/${id}/unfreeze`, {});
  }
}
