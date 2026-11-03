import { HttpClient } from '@angular/common/http';
import { computed, inject, Service, signal } from '@angular/core';
import { finalize, firstValueFrom, tap } from 'rxjs';
import { AuthResponse, LoginData, RegisterRequest, User } from './auth';

@Service()
export class AuthService {
  #http = inject(HttpClient);
  #inited = false;

  #user = signal<User | null>(null);
  #token = signal<string | null>(null);
  #ready = signal(false);

  isLoggedin = computed(() => this.user() !== null);
  ready = this.#ready.asReadonly();
  user = this.#user.asReadonly();
  token = this.#token.asReadonly();
  isAdmin = computed(() => this.user()?.roles.includes('ROLE_ADMIN') ?? false);

  async init() {
    if (this.#inited) return;
    this.#inited = true;
    try {
      const res = await firstValueFrom(
        this.#http.post<AuthResponse>('/api/auth/refresh', {}, { withCredentials: true }),
      );
      this.#user.set(this.#toUser(res));
      this.#token.set(res.accessToken);
    } catch {
      // Not logged in — that's fine
    } finally {
      this.#ready.set(true);
    }
  }

  login(data: LoginData) {
    return this.#http.post<AuthResponse>('/api/auth/login', data, { withCredentials: true }).pipe(
      tap((res) => {
        this.#token.set(res.accessToken);
        this.#user.set(this.#toUser(res));
      }),
    );
  }

  register(data: RegisterRequest) {
    return this.#http
      .post<AuthResponse>('/api/auth/register', data, { withCredentials: true })
      .pipe(
        tap((res) => {
          this.#token.set(res.accessToken);
          this.#user.set(this.#toUser(res));
        }),
      );
  }

  refresh() {
    return this.#http.post<AuthResponse>('/api/auth/refresh', {}, { withCredentials: true }).pipe(
      tap((res) => {
        this.#token.set(res.accessToken);
        this.#user.set(this.#toUser(res));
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

  #toUser(res: AuthResponse): User {
    return {
      id: res.userId,
      email: res.email,
      firstName: res.firstName,
      lastName: res.lastName,
      roles: res.roles ?? [],
    };
  }
}
