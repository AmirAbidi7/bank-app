import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { AccountService } from '../../../core/accounts/account-service';
import { Account, CreateAccountRequest } from '../../../core/accounts/account';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { PageHeader } from '../../../shared/page-header/page-header';
import { SummaryCard } from '../../../shared/summary-card/summary-card';
import { Modal } from '../../../shared/modal/modal';
import { NewAccountForm } from '../new-account-form/new-account-form';

@Component({
  selector: 'app-accounts-page',
  imports: [RouterLink, MatIconModule, StatusBadge, PageHeader, SummaryCard, Modal, NewAccountForm],
  templateUrl: './accounts-page.html',
  styleUrl: './accounts-page.css',
})
export class AccountsPage {
  accountService = inject(AccountService);

  accounts = signal<Account[]>([]);
  loading = signal(true);
  errorMessage = signal<string | null>(null);

  showNewAccountModal = signal(false);

  totalBalance = computed(() =>
    this.accounts().reduce((sum, a) => sum + a.balance, 0),
  );
  activeCount = computed(() =>
    this.accounts().filter((a) => a.status === 'ACTIVE').length,
  );

  constructor() {
    this.fetchAccounts();
  }

  fetchAccounts() {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.accountService.getAccounts().subscribe({
      next: (res) => {
        this.accounts.set(res);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load accounts. Please try again.');
        this.loading.set(false);
      },
    });
  }

  openNewAccountModal() {
    this.showNewAccountModal.set(true);
  }

  closeNewAccountModal() {
    this.showNewAccountModal.set(false);
  }

  onCreateAccount(data: CreateAccountRequest) {
    this.accountService.createAccount(data).subscribe({
      next: (newAccount) => {
        this.accounts.update((list) => [...list, newAccount]);
        this.closeNewAccountModal();
      },
      error: () => {
        this.errorMessage.set('Failed to create account. Please try again.');
      },
    });
  }
}
