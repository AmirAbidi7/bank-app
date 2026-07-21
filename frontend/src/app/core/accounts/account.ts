export interface Account {
  id: string;
  name: string;
  balance: number;
  cardNumber: string;
  status: 'ACTIVE' | 'FROZEN' | 'CLOSED';
}

export interface CreateAccountRequest {
  name: string;
  cardNumber: string;
  expiryMonth: number;
  expiryYear: number;
  initialBalance: number;
  email?: string;
  phoneNumber?: string;
}

export interface CashOperation {
  id: string;
  accountId: string;
  type: 'DEPOSIT' | 'WITHDRAWAL';
  amount: number;
  status: 'COMPLETED' | 'FAILED';
  failureReason?: string;
  createdAt: string;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}
