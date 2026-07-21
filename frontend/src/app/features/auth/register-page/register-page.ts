import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { RegisterData, RegisterRequest } from '../../../core/auth/auth';
import { form, FormField } from '@angular/forms/signals';
import { AuthService } from '../../../core/auth/auth-service';

@Component({
  selector: 'app-register-page',
  imports: [RouterLink, FormField],
  templateUrl: './register-page.html',
  styleUrl: './register-page.css',
})
export class RegisterPage {
  #router = inject(Router);
  #authService = inject(AuthService);

  registerModel = signal<RegisterData>({
    firstName: '',
    lastName: '',
    email: '',
    password: '',
    passwordConfirm: '',
  });

  errorMessage = signal<string | null>(null);
  #authRequest = computed<RegisterRequest>(() => {
    const { passwordConfirm, ...request } = this.registerModel();
    return request as RegisterRequest;
  });

  registerForm = form(this.registerModel);

  onSubmit(event: Event) {
    event.preventDefault();
    if (this.registerModel().password !== this.registerModel().passwordConfirm) {
      this.errorMessage.set('Password mismatch!');
      return;
    }

    this.#authService.register(this.#authRequest()).subscribe({
      next: () => this.#router.navigate(['/']),
      error: () =>
        this.errorMessage.set("Invalid data, please check to make sure everything's correct!"),
    });
  }
}
