import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { TransferRequest, TransferResponse } from './transaction';
import { Page } from '../accounts/account';

@Service()
export class TransactionService {
  #http = inject(HttpClient);

  createTransfer(data: TransferRequest) {
    return this.#http.post<TransferResponse>('/api/transfers', data);
  }

  getTransfer(id: string) {
    return this.#http.get<TransferResponse>(`/api/transfers/${id}`);
  }

  getTransfers(accountId?: string, page = 0, size = 20) {
    const params: Record<string, string | number> = { page, size };
    if (accountId) params['accountId'] = accountId;
    return this.#http.get<Page<TransferResponse>>('/api/transfers', { params });
  }
}
