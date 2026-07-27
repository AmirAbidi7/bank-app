import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';

import { NewTransferForm } from './new-transfer-form';

describe('NewTransferForm', () => {
  let component: NewTransferForm;
  let fixture: ComponentFixture<NewTransferForm>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [NewTransferForm],
      providers: [provideHttpClient()],
    }).compileComponents();

    fixture = TestBed.createComponent(NewTransferForm);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('accounts', []);
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});