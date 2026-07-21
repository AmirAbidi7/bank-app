export interface Receipt {
  id: string;
  transferId?: string;
  accountId: string;
  recipientEmail: string;
  amount: number;
  status: 'SENT' | 'FAILED';
  failureReason?: string;
  createdAt: string;
}
