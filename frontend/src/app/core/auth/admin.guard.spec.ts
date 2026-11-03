import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Router, UrlTree } from '@angular/router';
import { AuthService } from './auth-service';
import { adminGuard } from './admin.guard';

describe('AdminGuard', () => {
  const authValue = (isAdmin: boolean) => ({
    isLoggedin: () => true,
    isAdmin: () => isAdmin,
  });

  const setup = (isAdmin: boolean) => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: authValue(isAdmin) },
      ],
    });
    return {
      auth: TestBed.inject(AuthService) as unknown as { isAdmin: () => boolean },
      router: TestBed.inject(Router),
    };
  };

  it('should be created', () => {
    const guard = TestBed.runInInjectionContext(() => adminGuard());
    expect(typeof guard).toBe('function');
  });

  it('should allow admins through', () => {
    const { auth } = setup(true);
    const guard = TestBed.runInInjectionContext(() => adminGuard());
    expect(guard()).toBe(true);
    expect(auth.isAdmin()).toBe(true);
  });

  it('should redirect non-admins to accounts', () => {
    const { router } = setup(false);
    const guard = TestBed.runInInjectionContext(() => adminGuard());
    const result = guard();
    expect(result).toBeInstanceOf(UrlTree);
    expect((result as UrlTree).toString()).toContain('/accounts');
    expect(router).toBeTruthy();
  });
});
