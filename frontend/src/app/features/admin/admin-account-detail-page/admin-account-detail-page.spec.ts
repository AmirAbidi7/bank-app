import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';

import { AdminAccount } from '../../../core/admin/admin';
import { AdminService } from '../../../core/admin/admin-service';
import { AdminAccountDetailPage } from './admin-account-detail-page';

describe('AdminAccountDetailPage', () => {
  let component: AdminAccountDetailPage;
  let fixture: ComponentFixture<AdminAccountDetailPage>;

  const account: AdminAccount = {
    id: 'account-1',
    userId: 'user-1',
    name: 'Main Account',
    cardNumber: '1234',
    balance: 1500,
    status: 'UNDER_REVIEW',
    reviewReason: 'Suspicious transfer pattern',
    flaggedAt: '2026-01-01T10:00:00Z',
    flaggedByTransferId: 'transfer-9',
    createdAt: '2026-01-01T00:00:00Z',
  };

  let calls: string[] = [];

  const emptyPage = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 20,
    first: true,
    last: true,
  };

  const adminServiceMock = {
    getAccount: (id: string) => {
      calls.push(`getAccount:${id}`);
      return of(account);
    },
    getTransfers: (filters: unknown) => {
      calls.push('getTransfers');
      return of(emptyPage);
    },
    getCashOperations: (id: string) => {
      calls.push(`getCashOperations:${id}`);
      return of(emptyPage);
    },
    clearReview: (id: string) => {
      calls.push(`clearReview:${id}`);
      return of(account);
    },
    freeze: (id: string) => {
      calls.push(`freeze:${id}`);
      return of(account);
    },
    unfreeze: (id: string) => {
      calls.push(`unfreeze:${id}`);
      return of(account);
    },
  };

  beforeEach(async () => {
    calls = [];
    await TestBed.configureTestingModule({
      imports: [AdminAccountDetailPage],
      providers: [
        { provide: AdminService, useValue: adminServiceMock },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => 'account-1' } } },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AdminAccountDetailPage);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should render flag info for the flagged account', async () => {
    fixture.detectChanges();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('UNDER_REVIEW');
    expect(el.textContent).toContain('Suspicious transfer pattern');
  });

  it('should call clearReview with the account id', async () => {
    fixture.detectChanges();
    await fixture.whenStable();

    component.onClearReview();
    expect(calls).toContain('clearReview:account-1');
  });
});
