import { Component, output, signal } from '@angular/core';
import { form, FormField } from '@angular/forms/signals';
import { CreateAccountRequest } from '../../../core/accounts/account';

@Component({
  selector: 'app-new-account-form',
  imports: [FormField],
  templateUrl: './new-account-form.html',
  styleUrl: './new-account-form.css',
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