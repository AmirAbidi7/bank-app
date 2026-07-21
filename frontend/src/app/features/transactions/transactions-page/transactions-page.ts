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
  selectedAccountId = signal<string | null>(null);
  loading = signal(true);
  errorMessage = signal<string | null>(null);
  showNewTransferModal = signal(false);

  transferPage = signal(0);
  transferTotalPages = signal(0);

  constructor() {
    this.#accountService.getAccounts().subscribe({
      next: (accs) => this.accounts.set(accs),
    });
    this.fetchTransfers();
  }

  fetchTransfers(page = 0) {
    this.loading.set(true);
    this.errorMessage.set(null);
    const accountId = this.selectedAccountId();
    const obs = accountId
      ? this.#transactionService.getTransfers(accountId, page)
      : this.#transactionService.getTransfers('', page);

    obs.subscribe({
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
    this.selectedAccountId.set(accountId || null);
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
      error: () => {
        this.errorMessage.set('Transfer failed. Please try again.');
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
