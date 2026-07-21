import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LoginData } from '../../../core/auth/auth';
import { form, FormField } from '@angular/forms/signals';
import { AuthService } from '../../../core/auth/auth-service';

@Component({
  selector: 'app-login-page',
  imports: [RouterLink, FormField],
  templateUrl: './login-page.html',
  styleUrl: './login-page.css',
})
export class LoginPage {
  loginModel = signal<LoginData>({
    email: '',
    password: '',
  });
  errorMessage = signal<string | null>(null);

  loginForm = form(this.loginModel);

  #auth = inject(AuthService);
  #router = inject(Router);

  onSubmit(event: Event) {
    event.preventDefault();

    const credentials = this.loginModel();
    console.log('Logging in with: ', credentials);
    this.#auth.login(this.loginModel()).subscribe({
      next: () => this.#router.navigate(['/']),
      error: () => this.errorMessage.set('Error logging in'),
    });
  }
}
