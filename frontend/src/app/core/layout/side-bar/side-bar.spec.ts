import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AuthService } from '../../auth/auth-service';
import { SideBar } from './side-bar';

describe('SideBar', () => {
  let component: SideBar;
  let fixture: ComponentFixture<SideBar>;

  const authValue = (isAdmin: boolean) => ({
    isLoggedin: () => true,
    isAdmin: () => isAdmin,
    user: () => ({ firstName: 'Ada' }),
    ready: () => true,
    token: () => 'token',
  });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SideBar],
      providers: [provideRouter([]), { provide: AuthService, useValue: authValue(false) }],
    }).compileComponents();
  });

  it('should create', async () => {
    fixture = TestBed.createComponent(SideBar);
    component = fixture.componentInstance;
    await fixture.whenStable();
    expect(component).toBeTruthy();
  });

  it('should not show the admin nav item for non-admins', async () => {
    fixture = TestBed.createComponent(SideBar);
    component = fixture.componentInstance;
    await fixture.whenStable();
    fixture.detectChanges();

    expect(component.navItems().length).toBe(3);
    expect(component.navItems().some((i) => i.route === '/admin/accounts')).toBe(false);
  });

  it('should show the admin nav item for admins', async () => {
    await TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [SideBar],
      providers: [provideRouter([]), { provide: AuthService, useValue: authValue(true) }],
    }).compileComponents();

    fixture = TestBed.createComponent(SideBar);
    component = fixture.componentInstance;
    await fixture.whenStable();
    fixture.detectChanges();

    expect(component.navItems().some((i) => i.route === '/admin/accounts')).toBe(true);
  });
});
