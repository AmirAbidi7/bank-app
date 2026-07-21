import { Component, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NavBar } from './core/layout/nav-bar/nav-bar';
import { SideBar } from './core/layout/side-bar/side-bar';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, NavBar, SideBar],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly sidebarOpen = signal(true);

  protected toggleSidebar() {
    this.sidebarOpen.update((v) => !v);
  }
}
