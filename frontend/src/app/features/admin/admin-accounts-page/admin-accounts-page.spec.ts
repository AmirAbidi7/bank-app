import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { AdminAccount } from '../../../core/admin/admin';
import { AdminService } from '../../../core/admin/admin-service';
import { AdminAccountsPage } from './admin-accounts-page';

describe('AdminAccountsPage', () => {
  let component: AdminAccountsPage;
  let fixture: ComponentFixture<AdminAccountsPage>;

  const account: AdminAccount = {
    id: 'account-1',
    userId: 'user-1',
    name: 'Main Account',
    cardNumber: '1234',
    balance: 1500,
    status: 'UNDER_REVIEW',
    reviewReason: 'Suspicious transfer pattern',
    createdAt: '2026-01-01T00:00:00Z',
  };

  let calls: Array<{ filters?: unknown }> = [];

  const getAccountsMock = (filters?: unknown) => {
    calls.push({ filters });
    return of({
      content: [account],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 50,
      first: true,
      last: true,
    });
  };

  beforeEach(async () => {
    calls = [];
    await TestBed.configureTestingModule({
      imports: [AdminAccountsPage],
      providers: [{ provide: AdminService, useValue: { getAccounts: getAccountsMock } }],
    }).compileComponents();

    fixture = TestBed.createComponent(AdminAccountsPage);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should render accounts returned by the service', async () => {
    fixture.detectChanges();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Main Account');
    expect(el.textContent).toContain('UNDER_REVIEW');
  });

  it('should pass the status filter to the service when refetching', () => {
    component.statusFilter.set('UNDER_REVIEW');
    component.fetchAccounts();

    expect(calls[calls.length - 1].filters).toEqual(
      expect.objectContaining({ status: 'UNDER_REVIEW' }),
    );
  });
});
