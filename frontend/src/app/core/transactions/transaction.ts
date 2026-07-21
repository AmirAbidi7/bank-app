export interface TransferRequest {
  senderAccountId: string;
  recipientAccountId: string;
  amount: number;
  idempotencyKey?: string;
}

export interface TransferResponse {
  id: string;
  amount: number;
  status: 'PENDING' | 'COMPLETED' | 'FAILED';
  senderAccountId: string;
  recipientAccountId: string;
  createdAt: string;
  updatedAt: string;
}
