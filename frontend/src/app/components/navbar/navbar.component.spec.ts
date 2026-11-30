import {ComponentFixture, TestBed} from '@angular/core/testing';
import {HttpClient} from '@angular/common/http';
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

  it('shows the login button again when the session expires', () => {
    backend.expectOne(`${API_URL}/auth`).flush(true);
    backend.expectOne(`${API_URL}/user-profile`).flush({display_name: 'Meli', images: []});
    fixture.detectChanges();
    expect(el().textContent).toContain('Meli');

    TestBed.inject(HttpClient).get(`${API_URL}/playlists`).subscribe({error: () => undefined});
    backend.expectOne(`${API_URL}/playlists`).flush(null, {status: 401, statusText: 'Unauthorized'});
    fixture.detectChanges();
    expect(el().textContent).not.toContain('Meli');
    expect(el().textContent).toContain('Log in');
  });

  it('stays logged in when only the profile fails to load', () => {
    spyOn(console, 'error');
    backend.expectOne(`${API_URL}/auth`).flush(true);
    backend.expectOne(`${API_URL}/user-profile`).flush(null, {status: 502, statusText: 'Bad Gateway'});
    fixture.detectChanges();
    expect(el().querySelector('.profile-btn')).not.toBeNull();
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
