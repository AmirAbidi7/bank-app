import { Component, inject, output } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../auth/auth-service';

@Component({
  selector: 'app-nav-bar',
  imports: [MatIconModule, RouterLink],
  templateUrl: './nav-bar.html',
  styleUrl: './nav-bar.css',
})
export class NavBar {
  authService = inject(AuthService);
  toggleSidebar = output<void>();

  signOut() {
    this.authService.logout().subscribe({
      next: () => window.location.reload(),
      error: () => window.location.reload(),
    });
  }
}
