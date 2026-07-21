import { HttpClient } from '@angular/common/http';
import { computed, inject, Service, signal } from '@angular/core';
import { finalize, tap } from 'rxjs';
import { AuthResponse, LoginData, RegisterRequest, User } from './auth';

@Service()
export class AuthService {
  #http = inject(HttpClient);

  #user = signal<User | null>(null);
  #token = signal<string | null>(null);

  isLoggedin = computed(() => this.user() !== null);
  user = this.#user.asReadonly();

  constructor() {
    this.#http.post<AuthResponse>('/api/auth/refresh', {}, { withCredentials: true }).subscribe({
      next: (res) => {
        this.#user.set({
          id: res.userId,
          email: res.email,
          firstName: res.firstName,
          lastName: res.lastName,
        });
        this.#token.set(res.accessToken);
      },
      error: () => {},
    });
  }

  login(data: LoginData) {
    return this.#http.post<AuthResponse>('/api/auth/login', data, { withCredentials: true }).pipe(
      tap((res) => {
        this.#token.set(res.accessToken);
        this.#user.set({
          id: res.userId,
          firstName: res.firstName,
          lastName: res.lastName,
          email: res.email,
        });
      }),
    );
  }

  register(data: RegisterRequest) {
    return this.#http
      .post<AuthResponse>('/api/auth/register', data, { withCredentials: true })
      .pipe(
        tap((res) => {
          this.#token.set(res.accessToken);
          this.#user.set({
            id: res.userId,
            firstName: res.firstName,
            lastName: res.lastName,
            email: res.email,
          });
        }),
      );
  }

  refresh() {
    return this.#http.post<AuthResponse>('/api/auth/refresh', {}, { withCredentials: true }).pipe(
      tap((res) => {
        this.#token.set(res.accessToken);
        this.#user.set({
          id: res.userId,
          firstName: res.firstName,
          lastName: res.lastName,
          email: res.email,
        });
      }),
    );
  }

  logout() {
    return this.#http.post('/api/auth/logout', {}, { withCredentials: true }).pipe(
      finalize(() => {
        this.#user.set(null);
        this.#token.set(null);
      }),
    );
  }
}
