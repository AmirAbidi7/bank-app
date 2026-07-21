import { Component, input, output } from '@angular/core';

@Component({
  selector: 'app-modal',
  styleUrl: './modal.css',
  template: `
    @if (open()) {
      <div
        class="fixed inset-0 z-50 flex items-center justify-center bg-black/50"
        (click)="onBackdropClick()"
      >
        <div
          class="bg-white rounded-lg shadow-xl w-full max-w-md mx-4 max-h-[90vh] overflow-y-auto"
          (click)="$event.stopPropagation()"
        >
          <div class="flex items-center justify-between border-b border-zinc-200 px-6 py-4">
            <h2 class="text-lg font-bold text-blue-950">{{ title() }}</h2>
            <button
              class="text-zinc-400 hover:text-zinc-600 cursor-pointer text-xl leading-none"
              (click)="close.emit()"
            >&times;</button>
          </div>
          <div class="px-6 py-4">
            <ng-content />
          </div>
        </div>
      </div>
    }
  `,
})
export class Modal {
  open = input(false);
  title = input.required<string>();
  close = output<void>();

  onBackdropClick() {
    this.close.emit();
  }
}
