import { Routes } from '@angular/router';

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
    path: 'accounts',
    loadComponent: () =>
      import('./features/accounts/accounts-page/accounts-page').then((c) => c.AccountsPage),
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
    path: '',
    redirectTo: '/accounts',
    pathMatch: 'full',
  },
];
