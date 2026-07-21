import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { NotificationService } from '../../../core/notifications/notification-service';
import { AccountService } from '../../../core/accounts/account-service';
import { Receipt } from '../../../core/notifications/notification';
import { Account, Page } from '../../../core/accounts/account';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { PageHeader } from '../../../shared/page-header/page-header';
import { Modal } from '../../../shared/modal/modal';

@Component({
  selector: 'app-notifications-page',
  imports: [DatePipe, StatusBadge, PageHeader, Modal],
  templateUrl: './notifications-page.html',
  styleUrl: './notifications-page.css',
})
export class NotificationsPage {
  #notificationService = inject(NotificationService);
  #accountService = inject(AccountService);

  accounts = signal<Account[]>([]);
  receipts = signal<Receipt[]>([]);
  selectedAccountId = signal<string | null>(null);
  selectedStatus = signal<string | null>(null);
  loading = signal(true);
  errorMessage = signal<string | null>(null);

  receiptPage = signal(0);
  receiptTotalPages = signal(0);

  selectedReceipt = signal<Receipt | null>(null);
  showDetailModal = signal(false);

  constructor() {
    this.#accountService.getAccounts().subscribe({
      next: (accs) => this.accounts.set(accs),
    });
    this.fetchNotifications();
  }

  fetchNotifications(page = 0) {
    this.loading.set(true);
    this.errorMessage.set(null);
    const params: { accountId?: string; status?: string; page?: number; size?: number } = {
      page, size: 20,
    };
    if (this.selectedAccountId()) params.accountId = this.selectedAccountId()!;
    if (this.selectedStatus()) params.status = this.selectedStatus()!;

    this.#notificationService.getNotifications(params).subscribe({
      next: (res: Page<Receipt>) => {
        this.receipts.set(res.content);
        this.receiptPage.set(res.number);
        this.receiptTotalPages.set(res.totalPages);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load notifications.');
        this.loading.set(false);
      },
    });
  }

  filterByAccount(accountId: string) {
    this.selectedAccountId.set(accountId || null);
    this.fetchNotifications();
  }

  filterByStatus(status: string) {
    this.selectedStatus.set(status || null);
    this.fetchNotifications();
  }

  openDetail(receipt: Receipt) {
    this.selectedReceipt.set(receipt);
    this.showDetailModal.set(true);
  }

  closeDetail() {
    this.showDetailModal.set(false);
    this.selectedReceipt.set(null);
  }

  prevPage() {
    if (this.receiptPage() > 0) this.fetchNotifications(this.receiptPage() - 1);
  }

  nextPage() {
    if (this.receiptPage() < this.receiptTotalPages() - 1)
      this.fetchNotifications(this.receiptPage() + 1);
  }
}
