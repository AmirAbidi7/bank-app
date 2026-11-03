import { Page } from '../accounts/account';

export type AdminAccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED' | 'UNDER_REVIEW';

export interface AdminAccount {
  id: string;
  userId: string;
  name: string;
  cardNumber: string;
  balance: number;
  status: AdminAccountStatus;
  reviewReason?: string;
  flaggedAt?: string;
  flaggedByTransferId?: string;
  createdAt: string;
}

export interface AdminTransfer {
  id: string;
  amount: number;
  status: string;
  senderAccountId: string;
  recipientAccountId: string;
  createdAt: string;
  updatedAt: string;
  fraudScore: number;
  fraudReasons: string[];
  fraudModelVersion?: string;
  fraudCheckedAt?: string;
}

export interface AdminAccountFilters {
  status?: string;
  q?: string;
  page?: number;
  size?: number;
}

export interface AdminTransferFilters {
  accountId?: string;
  status?: string;
  page?: number;
  size?: number;
}
