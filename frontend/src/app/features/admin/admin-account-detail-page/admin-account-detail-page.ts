import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { DatePipe } from '@angular/common';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { PageHeader } from '../../../shared/page-header/page-header';
import { AdminAccount, AdminTransfer } from '../../../core/admin/admin';
import { AdminService } from '../../../core/admin/admin-service';
import { CashOperation, Page } from '../../../core/accounts/account';

const EMPTY_PAGE: Page<CashOperation> = {
  content: [],
  totalElements: 0,
  totalPages: 0,
  number: 0,
  size: 20,
  first: true,
  last: true,
};

@Component({
  selector: 'app-admin-account-detail-page',
  imports: [DatePipe, StatusBadge, PageHeader],
  templateUrl: './admin-account-detail-page.html',
  styleUrl: './admin-account-detail-page.css',
})
export class AdminAccountDetailPage implements OnInit {
  adminService = inject(AdminService);
  #route = inject(ActivatedRoute);

  accountId = computed(() => this.#route.snapshot.paramMap.get('id') ?? '');
  account = signal<AdminAccount | null>(null);
  transfers = signal<AdminTransfer[]>([]);
  cashOperations = signal<Page<CashOperation>>(EMPTY_PAGE);
  loading = signal(true);
  errorMessage = signal<string | null>(null);

  constructor() {}

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.adminService.getAccount(this.accountId()).subscribe({
      next: (acc) => {
        this.account.set(acc);
        this.loading.set(false);
        this.loadTransfers();
      },
      error: () => {
        this.errorMessage.set('Failed to load account.');
        this.loading.set(false);
      },
    });
  }

  loadTransfers() {
    const accountId = this.accountId();
    if (!accountId) {
      this.loading.set(false);
      return;
    }
    this.adminService.getTransfers({ accountId }).subscribe({
      next: (res) => {
        this.transfers.set(res.content);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load transactions.');
        this.loading.set(false);
      },
    });
  }

  loadCashOperations() {
    const accountId = this.accountId();
    if (!accountId) return;
    this.adminService.getCashOperations(accountId).subscribe({
      next: (res) => this.cashOperations.set(res),
      error: () => this.cashOperations.set(EMPTY_PAGE),
    });
  }

  onClearReview() {
    const acc = this.account();
    if (!acc) return;
    this.adminService.clearReview(acc.id).subscribe({
      next: () => this.load(),
      error: () => this.errorMessage.set('Failed to clear review.'),
    });
  }

  onFreeze() {
    const acc = this.account();
    if (!acc) return;
    this.adminService.freeze(acc.id).subscribe({
      next: () => this.load(),
      error: () => this.errorMessage.set('Failed to freeze account.'),
    });
  }

  onUnfreeze() {
    const acc = this.account();
    if (!acc) return;
    this.adminService.unfreeze(acc.id).subscribe({
      next: () => this.load(),
      error: () => this.errorMessage.set('Failed to unfreeze account.'),
    });
  }
}
