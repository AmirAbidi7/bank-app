import { Component, inject, input, output, signal } from '@angular/core';
import { form, FormField } from '@angular/forms/signals';
import { TransferRequest } from '../../../core/transactions/transaction';
import { Account } from '../../../core/accounts/account';
import { AccountService } from '../../../core/accounts/account-service';

@Component({
  selector: 'app-new-transfer-form',
  imports: [FormField],
  template: `
    <form class="flex flex-col gap-4" (submit)="onSubmit($event)">
      <div class="flex flex-col gap-1.5">
        <label for="transfer-sender" class="text-sm font-medium text-zinc-700">From Account</label>
        <select id="transfer-sender"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.senderAccountId">
          <option value="">Select an account</option>
          @for (acc of accounts(); track acc.id) {
            <option [value]="acc.id">{{ acc.name }} ({{ acc.cardNumber }})</option>
          }
        </select>
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="transfer-recipient" class="text-sm font-medium text-zinc-700">Recipient Card Number</label>
        <input id="transfer-recipient" type="text" placeholder="Recipient's card number"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.recipientAccountId" />
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="transfer-amount" class="text-sm font-medium text-zinc-700">Amount (TND)</label>
          <input id="transfer-amount" type="number" step="0.01" placeholder="0.00"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.amount" />
      </div>

      @if (errorMessage(); as msg) {
        <p class="text-sm text-red-600">{{ msg }}</p>
      }

      <div class="flex justify-end gap-3 mt-2">
        <button type="button"
          class="cursor-pointer rounded-lg border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 transition-colors hover:bg-zinc-50"
          (click)="cancelled.emit()">Cancel</button>
        <button type="submit"
          class="cursor-pointer rounded-lg bg-blue-950 px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-blue-900 disabled:opacity-50"
          [disabled]="submitting()">
          {{ submitting() ? 'Sending...' : 'Send Transfer' }}
        </button>
      </div>
    </form>
  `,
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
