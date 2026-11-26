import {ComponentFixture, TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {NavbarComponent} from './navbar.component';
import {AuthService} from '../../services/auth/auth.service';
import {API_URL} from '../../config';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('NavbarComponent', () => {
  let fixture: ComponentFixture<NavbarComponent>;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({imports: [NavbarComponent], providers: TEST_PROVIDERS});
    fixture = TestBed.createComponent(NavbarComponent);
    backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  const el = () => fixture.nativeElement as HTMLElement;

  it('shows the login button for guests', () => {
    backend.expectOne(`${API_URL}/auth`).flush(false);
    fixture.detectChanges();
    expect(el().textContent).toContain('Log in');
    backend.verify(); // no profile request
  });

  it('shows the user and logs out from the menu', () => {
    backend.expectOne(`${API_URL}/auth`).flush(true);
    backend.expectOne(`${API_URL}/user-profile`).flush({display_name: 'Meli', images: []});
    fixture.detectChanges();
    expect(el().textContent).toContain('Meli');

    const logout = spyOn(TestBed.inject(AuthService), 'logout');
    (el().querySelector('.profile-btn') as HTMLButtonElement).click();
    fixture.detectChanges();
    const link = [...el().querySelectorAll('.menu a')].find(a => a.textContent?.includes('Log out')) as HTMLElement;
    link.click();

    expect(logout).toHaveBeenCalled();
  });
});
