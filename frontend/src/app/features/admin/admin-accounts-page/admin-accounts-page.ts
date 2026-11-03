import { Component, inject, signal } from '@angular/core';

import { AdminAccount, AdminAccountFilters } from '../../../core/admin/admin';
import { AdminService } from '../../../core/admin/admin-service';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { PageHeader } from '../../../shared/page-header/page-header';

@Component({
  selector: 'app-admin-accounts-page',
  imports: [StatusBadge, PageHeader],
  templateUrl: './admin-accounts-page.html',
  styleUrl: './admin-accounts-page.css',
})
export class AdminAccountsPage {
  adminService = inject(AdminService);

  accounts = signal<AdminAccount[]>([]);
  loading = signal(true);
  errorMessage = signal<string | null>(null);
  searchQuery = signal('');
  statusFilter = signal<string>('ALL');
  statuses = ['ALL', 'ACTIVE', 'UNDER_REVIEW', 'FROZEN', 'CLOSED'];

  constructor() {
    this.fetchAccounts();
  }

  fetchAccounts() {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.adminService.getAccounts(this.buildFilters()).subscribe({
      next: (res) => {
        this.accounts.set(res.content);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set('Failed to load accounts. Please try again.');
        this.loading.set(false);
      },
    });
  }

  private buildFilters(): AdminAccountFilters {
    return {
      status: this.statusFilter() === 'ALL' ? undefined : this.statusFilter(),
      q: this.searchQuery() || undefined,
      page: 0,
      size: 50,
    };
  }

  onSearch(event: Event) {
    this.searchQuery.set((event.target as HTMLInputElement).value);
    this.fetchAccounts();
  }

  onStatusChange(event: Event) {
    this.statusFilter.set((event.target as HTMLSelectElement).value);
    this.fetchAccounts();
  }
}
