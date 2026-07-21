import { Component, output, signal } from '@angular/core';
import { form, FormField } from '@angular/forms/signals';
import { CreateAccountRequest } from '../../../core/accounts/account';

@Component({
  selector: 'app-new-account-form',
  imports: [FormField],
  template: `
    <form class="flex flex-col gap-4" (submit)="onSubmit($event)">
      <div class="flex flex-col gap-1.5">
        <label for="acct-name" class="text-sm font-medium text-zinc-700">Account Name</label>
        <input id="acct-name" type="text" placeholder="e.g. Savings"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.name" />
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="acct-card" class="text-sm font-medium text-zinc-700">Card Number</label>
        <input id="acct-card" type="text" placeholder="16-digit card number"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.cardNumber" />
      </div>

      <div class="flex gap-4">
        <div class="flex flex-1 flex-col gap-1.5">
          <label for="acct-exp-month" class="text-sm font-medium text-zinc-700">Expiry Month</label>
          <input id="acct-exp-month" type="number" min="1" max="12" placeholder="1-12"
            class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
            [formField]="formField.expiryMonth" />
        </div>
        <div class="flex flex-1 flex-col gap-1.5">
          <label for="acct-exp-year" class="text-sm font-medium text-zinc-700">Expiry Year</label>
          <input id="acct-exp-year" type="number" min="26" max="99" placeholder="26-99"
            class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
            [formField]="formField.expiryYear" />
        </div>
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="acct-balance" class="text-sm font-medium text-zinc-700">Initial Balance</label>
        <input id="acct-balance" type="number" min="0" step="0.01" placeholder="0.00"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.initialBalance" />
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="acct-email" class="text-sm font-medium text-zinc-700">Email (optional)</label>
        <input id="acct-email" type="email" placeholder="you@example.com"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.email" />
      </div>

      <div class="flex flex-col gap-1.5">
        <label for="acct-phone" class="text-sm font-medium text-zinc-700">Phone (optional)</label>
        <input id="acct-phone" type="text" placeholder="12345678"
          class="rounded-lg border border-zinc-300 px-4 py-2.5 text-sm text-zinc-900 outline-none transition-colors focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10"
          [formField]="formField.phoneNumber" />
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
          {{ submitting() ? 'Creating...' : 'Create Account' }}
        </button>
      </div>
    </form>
  `,
})
export class NewAccountForm {
  submitted = output<CreateAccountRequest>();
  cancelled = output<void>();

  errorMessage = signal<string | null>(null);
  submitting = signal(false);

  formModel = signal<CreateAccountRequest>({
    name: '',
    cardNumber: '',
    expiryMonth: 1,
    expiryYear: 26,
    initialBalance: 0,
    email: '',
    phoneNumber: '',
  });

  formField = form(this.formModel);

  onSubmit(event: Event) {
    event.preventDefault();
    this.submitting.set(true);
    this.errorMessage.set(null);
    this.submitted.emit(this.formModel());
  }
}
