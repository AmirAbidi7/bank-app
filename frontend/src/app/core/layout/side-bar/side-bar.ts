import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink, RouterLinkActive } from '@angular/router';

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
  isOpen = input(true);

  readonly navItems: NavItem[] = [
    { label: 'Home', route: '/', icon: 'home' },
    { label: 'Accounts', route: '/accounts', icon: 'account_balance' },
    { label: 'Transactions', route: '/transactions', icon: 'swap_horiz' },
    { label: 'Notifications', route: '/notifications', icon: 'notifications' },
  ];
}
