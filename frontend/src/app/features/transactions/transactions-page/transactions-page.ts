import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { TransactionService } from '../../../core/transactions/transaction-service';
import { AccountService } from '../../../core/accounts/account-service';
import { TransferRequest, TransferResponse } from '../../../core/transactions/transaction';
import { Account, Page } from '../../../core/accounts/account';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { PageHeader } from '../../../shared/page-header/page-header';
import { Modal } from '../../../shared/modal/modal';
import { NewTransferForm } from '../new-transfer-form/new-transfer-form';

@Component({
  selector: 'app-transactions-page',
  imports: [DatePipe, StatusBadge, PageHeader, Modal, NewTransferForm],
  templateUrl: './transactions-page.html',
  styleUrl: './transactions-page.css',
})
export class TransactionsPage {
  #transactionService = inject(TransactionService);
  #accountService = inject(AccountService);

  accounts = signal<Account[]>([]);
  transfers = signal<TransferResponse[]>([]);
  selectedAccountId = signal<string>('');
  loading = signal(true);
  errorMessage = signal<string | null>(null);
  showNewTransferModal = signal(false);

  transferPage = signal(0);
  transferTotalPages = signal(0);

  constructor() {
    this.#accountService.getAccounts().subscribe({
      next: (accs) => {
        this.accounts.set(accs);
        if (accs.length > 0) {
          this.selectedAccountId.set(accs[0].id);
          this.fetchTransfers();
        } else {
          this.loading.set(false);
        }
      },
      error: () => {
        this.errorMessage.set('Failed to load accounts.');
        this.loading.set(false);
      },
    });
  }

  fetchTransfers(page = 0) {
    const accountId = this.selectedAccountId();
    if (!accountId) return;
    this.loading.set(true);
    this.errorMessage.set(null);
    this.#transactionService.getTransfers(accountId, page).subscribe({
      next: (res: Page<TransferResponse>) => {
        this.transfers.set(res.content);
        this.transferPage.set(res.number);
        this.transferTotalPages.set(res.totalPages);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load transactions.');
        this.loading.set(false);
      },
    });
  }

  filterByAccount(accountId: string) {
    this.selectedAccountId.set(accountId);
    this.fetchTransfers();
  }

  openNewTransferModal() {
    this.showNewTransferModal.set(true);
  }

  closeNewTransferModal() {
    this.showNewTransferModal.set(false);
  }

  onCreateTransfer(data: TransferRequest) {
    this.#transactionService.createTransfer(data).subscribe({
      next: (transfer) => {
        this.transfers.update((list) => [transfer, ...list]);
        this.closeNewTransferModal();
      },
      error: (err: { error?: { message?: string } }) => {
        this.errorMessage.set(err?.error?.message ?? 'Transfer failed. Please try again.');
      },
    });
  }

  prevPage() {
    if (this.transferPage() > 0) this.fetchTransfers(this.transferPage() - 1);
  }

  nextPage() {
    if (this.transferPage() < this.transferTotalPages() - 1)
      this.fetchTransfers(this.transferPage() + 1);
  }
}
