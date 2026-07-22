import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';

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
  readonly navItems: NavItem[] = [
    { label: 'Accounts', route: '/accounts', icon: 'account_balance' },
    { label: 'Transactions', route: '/transactions', icon: 'swap_horiz' },
    { label: 'Notifications', route: '/notifications', icon: 'notifications' },
  ];
}
