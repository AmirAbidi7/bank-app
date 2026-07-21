import { Component, input } from '@angular/core';

@Component({
  selector: 'app-summary-card',
  styleUrl: './summary-card.css',
  template: `
    <div
      class="border-l-4 border-blue-950 border-r border-t border-b border-zinc-200 bg-white shadow-sm rounded-lg p-4 flex flex-col gap-1"
    >
      <span class="text-sm text-zinc-500">{{ label() }}</span>
      <span class="text-2xl font-bold text-blue-950">{{ value() }}</span>
    </div>
  `,
})
export class SummaryCard {
  label = input.required<string>();
  value = input.required<string>();
}
