import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NavBar } from '../nav-bar/nav-bar';
import { SideBar } from '../side-bar/side-bar';

@Component({
  selector: 'app-authenticated-layout',
  imports: [RouterOutlet, NavBar, SideBar],
  template: `
    <div class="flex">
      <app-side-bar />
      <div class="flex flex-col flex-1 min-h-screen gap-2">
        <app-nav-bar />
        <router-outlet />
      </div>
    </div>
  `,
})
export class AuthenticatedLayout {}
