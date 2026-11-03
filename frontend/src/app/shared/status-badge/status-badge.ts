import { Component, input } from '@angular/core';

@Component({
  selector: 'app-status-badge',
  styleUrl: './status-badge.css',
  template: `
    <span
      class="inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium"
      [class]="colorClass()"
    >
      {{ value() }}
    </span>
  `,
})
export class StatusBadge {
  value = input.required<string>();
  status = input.required<string>();

  colorClass() {
    const s = this.status();
    if (s === 'ACTIVE' || s === 'COMPLETED' || s === 'SENT')
      return 'bg-green-100 text-green-800';
    if (s === 'PENDING')
      return 'bg-yellow-100 text-yellow-800';
    if (s === 'FROZEN' || s === 'UNDER_REVIEW')
      return 'bg-amber-100 text-amber-800';
    if (s === 'FAILED' || s === 'CLOSED' || s === 'FRAUD_BLOCKED')
      return 'bg-red-100 text-red-800';
    return 'bg-zinc-100 text-zinc-800';
  }
}
