import { inject } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { filter, from, map, switchMap, take } from 'rxjs';
import { AuthService } from './auth-service';

export const authGuard = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const ready$ = toObservable(auth.ready);

  return from(auth.init()).pipe(
    switchMap(() => ready$.pipe(
      filter(r => r),
      take(1),
      map(() => {
        if (!auth.isLoggedin()) {
          return router.parseUrl('/login');
        }
        return true;
      }),
    )),
  );
};
