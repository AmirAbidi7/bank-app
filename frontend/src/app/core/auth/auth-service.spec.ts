import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';

import { AuthService } from './auth-service';

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should be admin when roles include ROLE_ADMIN', async () => {
    const pending = firstValueFrom(service.refresh());
    const req = httpMock.expectOne('/api/auth/refresh');
    req.flush({
      userId: 'user-1',
      email: 'admin@bank.com',
      firstName: 'Ada',
      lastName: 'Admin',
      roles: ['ROLE_ADMIN'],
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
      expiresIn: 900,
    });
    await pending;

    expect(service.isAdmin()).toBe(true);
  });

  it('should not be admin without ROLE_ADMIN', async () => {
    const pending = firstValueFrom(service.refresh());
    const req = httpMock.expectOne('/api/auth/refresh');
    req.flush({
      userId: 'user-1',
      email: 'user@bank.com',
      firstName: 'Ugo',
      lastName: 'User',
      roles: ['USER'],
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
      expiresIn: 900,
    });
    await pending;

    expect(service.isAdmin()).toBe(false);
  });
});
