import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { AccountService } from '../../../core/accounts/account-service';
import { Account, CashOperation, Page } from '../../../core/accounts/account';
import { StatusBadge } from '../../../shared/status-badge/status-badge';

@Component({
  selector: 'app-account-detail-page',
  imports: [RouterLink, DatePipe, MatIconModule, StatusBadge],
  templateUrl: './account-detail-page.html',
  styleUrl: './account-detail-page.css',
})
export class AccountDetailPage {
  #route = inject(ActivatedRoute);
  #accountService = inject(AccountService);

  account = signal<Account | null>(null);
  cashOps = signal<CashOperation[]>([]);
  cashOpsPage = signal(0);
  cashOpsTotalPages = signal(0);
  loading = signal(true);
  notFound = signal(false);
  errorMessage = signal<string | null>(null);

  constructor() {
    const id = this.#route.snapshot.paramMap.get('id');
    if (id) this.loadAccount(id);
  }

  loadAccount(id: string) {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.notFound.set(false);

    this.#accountService.getAccount(id).subscribe({
      next: (acc) => {
        this.account.set(acc);
        this.loadCashOps(id, 0);
      },
      error: (err) => {
        this.loading.set(false);
        if (err.status === 404) this.notFound.set(true);
        else this.errorMessage.set('Failed to load account details.');
      },
    });
  }

  loadCashOps(accountId: string, page: number) {
    this.#accountService.getCashOperations(accountId, page).subscribe({
      next: (res: Page<CashOperation>) => {
        this.cashOps.set(res.content);
        this.cashOpsPage.set(res.number);
        this.cashOpsTotalPages.set(res.totalPages);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load transaction history.');
        this.loading.set(false);
      },
    });
  }

  prevPage() {
    const account = this.account();
    if (account && this.cashOpsPage() > 0)
      this.loadCashOps(account.id, this.cashOpsPage() - 1);
  }

  nextPage() {
    const account = this.account();
    if (account && this.cashOpsPage() < this.cashOpsTotalPages() - 1)
      this.loadCashOps(account.id, this.cashOpsPage() + 1);
  }

  cashOpTypeClass(type: string) {
    return type === 'DEPOSIT'
      ? 'bg-green-100 text-green-800'
      : 'bg-red-100 text-red-800';
  }
}
