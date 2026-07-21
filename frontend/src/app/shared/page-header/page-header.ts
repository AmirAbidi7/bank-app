import { Component, input } from '@angular/core';

@Component({
  selector: 'app-page-header',
  styleUrl: './page-header.css',
  template: `
    <div class="flex items-center justify-between mb-6">
      <h1 class="text-2xl font-bold text-blue-950">{{ title() }}</h1>
      <ng-content />
    </div>
  `,
})
export class PageHeader {
  title = input.required<string>();
}
