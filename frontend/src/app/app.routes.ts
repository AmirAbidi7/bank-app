import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { adminGuard } from './core/auth/admin.guard';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./features/auth/login-page/login-page').then((c) => c.LoginPage),
  },
  {
    path: 'register',
    loadComponent: () =>
      import('./features/auth/register-page/register-page').then((c) => c.RegisterPage),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./core/layout/authenticated-layout/authenticated-layout').then(
        (c) => c.AuthenticatedLayout,
      ),
    children: [
      {
        path: 'accounts',
        children: [
          {
            path: '',
            loadComponent: () =>
              import('./features/accounts/accounts-page/accounts-page').then((c) => c.AccountsPage),
          },
          {
            path: ':id',
            loadComponent: () =>
              import('./features/accounts/account-detail-page/account-detail-page').then(
                (c) => c.AccountDetailPage,
              ),
          },
        ],
      },
      {
        path: 'transactions',
        loadComponent: () =>
          import('./features/transactions/transactions-page/transactions-page').then(
            (c) => c.TransactionsPage,
          ),
      },
      {
        path: 'notifications',
        loadComponent: () =>
          import('./features/notifications/notifications-page/notifications-page').then(
            (c) => c.NotificationsPage,
          ),
      },
      {
        path: 'admin',
        canActivate: [authGuard, adminGuard],
        children: [
          {
            path: 'accounts',
            loadComponent: () =>
              import('./features/admin/admin-accounts-page/admin-accounts-page').then(
                (c) => c.AdminAccountsPage,
              ),
          },
          {
            path: 'accounts/:id',
            canActivate: [authGuard, adminGuard],
            loadComponent: () =>
              import('./features/admin/admin-account-detail-page/admin-account-detail-page').then(
                (c) => c.AdminAccountDetailPage,
              ),
          },
        ],
      },
      {
        path: '',
        redirectTo: '/accounts',
        pathMatch: 'full',
      },
    ],
  },
];
