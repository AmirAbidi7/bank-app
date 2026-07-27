import { Component, inject, input, output, signal } from '@angular/core';
import { form, FormField } from '@angular/forms/signals';
import { TransferRequest } from '../../../core/transactions/transaction';
import { Account } from '../../../core/accounts/account';
import { AccountService } from '../../../core/accounts/account-service';

@Component({
  selector: 'app-new-transfer-form',
  imports: [FormField],
  templateUrl: './new-transfer-form.html',
  styleUrl: './new-transfer-form.css',
})
export class NewTransferForm {
  #accountService = inject(AccountService);

  accounts = input.required<Account[]>();
  submitted = output<TransferRequest>();
  cancelled = output<void>();

  errorMessage = signal<string | null>(null);
  submitting = signal(false);

  formModel = signal<TransferRequest>({
    senderAccountId: '',
    recipientAccountId: '',
    amount: 0,
    idempotencyKey: crypto.randomUUID(),
  });

  formField = form(this.formModel);

  onSubmit(event: Event) {
    event.preventDefault();
    this.submitting.set(true);
    this.errorMessage.set(null);
    const cardNumber = this.formField.recipientAccountId().value();
    this.#accountService.getAccountIdByCardNumber(cardNumber).subscribe({
      next: (res) => {
        this.submitted.emit({
          senderAccountId: this.formField.senderAccountId().value(),
          recipientAccountId: res.accountId,
          amount: this.formField.amount().value(),
          idempotencyKey: this.formField.idempotencyKey?.().value() ?? crypto.randomUUID(),
        });
      },
      error: (err) => {
        if (err.status === 404) {
          this.errorMessage.set('No account found with this card number.');
        } else {
          this.errorMessage.set('Failed to verify card number.');
        }
        this.submitting.set(false);
      },
    });
  }
}