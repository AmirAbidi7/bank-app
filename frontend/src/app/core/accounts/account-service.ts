import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { Account, CashOperation, CreateAccountRequest, Page } from './account';

@Service()
export class AccountService {
  #http = inject(HttpClient);

  getAccounts() {
    return this.#http.get<Account[]>('/api/accounts');
  }

  getAccount(id: string) {
    return this.#http.get<Account>(`/api/accounts/${id}`);
  }

  createAccount(data: CreateAccountRequest) {
    return this.#http.post<Account>('/api/accounts', data);
  }

  getCashOperations(id: string, page = 0, size = 20) {
    return this.#http.get<Page<CashOperation>>(`/api/accounts/${id}/cash-operations`, {
      params: { page, size },
    });
  }
}
