import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../../auth/auth-service';

interface NavItem {
  label: string;
  route: string;
  icon: string;
}

@Component({
  selector: 'app-side-bar',
  imports: [RouterLink, RouterLinkActive, MatIconModule],
  templateUrl: './side-bar.html',
  styleUrl: './side-bar.css',
})
export class SideBar {
  authService = inject(AuthService);

  readonly navItems = computed<NavItem[]>(() => {
    const items: NavItem[] = [
      { label: 'Accounts', route: '/accounts', icon: 'account_balance' },
      { label: 'Transactions', route: '/transactions', icon: 'swap_horiz' },
      { label: 'Notifications', route: '/notifications', icon: 'notifications' },
    ];
    if (this.authService.isAdmin()) {
      items.push({ label: 'Admin', route: '/admin/accounts', icon: 'shield' });
    }
    return items;
  });
}
