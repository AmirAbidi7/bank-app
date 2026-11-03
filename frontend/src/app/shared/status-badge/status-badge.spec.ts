import { ComponentFixture, TestBed } from '@angular/core/testing';

import { StatusBadge } from './status-badge';

describe('StatusBadge', () => {
  let fixture: ComponentFixture<StatusBadge>;
  let component: StatusBadge;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StatusBadge],
    }).compileComponents();

    fixture = TestBed.createComponent(StatusBadge);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('value', 'ACTIVE');
    fixture.componentRef.setInput('status', 'ACTIVE');
  });

  it('should create', () => {
    fixture.detectChanges();
    expect(component).toBeTruthy();
  });

  it('should use green for ACTIVE', () => {
    expect(component.colorClass()).toBe('bg-green-100 text-green-800');
  });

  it('should use amber for UNDER_REVIEW', () => {
    fixture.componentRef.setInput('status', 'UNDER_REVIEW');
    expect(component.colorClass()).toBe('bg-amber-100 text-amber-800');
  });

  it('should use red for FRAUD_BLOCKED', () => {
    fixture.componentRef.setInput('status', 'FRAUD_BLOCKED');
    expect(component.colorClass()).toBe('bg-red-100 text-red-800');
  });
});
