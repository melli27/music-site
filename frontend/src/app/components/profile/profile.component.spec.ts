import {TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {ProfileComponent} from './profile.component';
import {API_URL} from '../../config';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('ProfileComponent', () => {
  it('explains when the profile cannot be loaded and can try again', () => {
    spyOn(console, 'error');
    TestBed.configureTestingModule({imports: [ProfileComponent], providers: TEST_PROVIDERS});
    const fixture = TestBed.createComponent(ProfileComponent);
    const backend = TestBed.inject(HttpTestingController);
    const el = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    expect(el.textContent).toContain('Loading');

    backend.expectOne(`${API_URL}/user-profile`).flush(null, {status: 502, statusText: 'Bad Gateway'});
    fixture.detectChanges();
    expect(el.textContent).toContain('load your Spotify profile');

    (el.querySelector('.load-state button') as HTMLButtonElement).click();
    fixture.detectChanges();
    backend.expectOne(`${API_URL}/user-profile`).flush({
      display_name: 'Meli', id: 'meli1', images: [], followers: null, external_urls: {spotify: 'https://open.spotify.com'}
    });
    fixture.detectChanges();
    expect(el.querySelector('.profile-name')?.textContent).toContain('Meli');
    expect(el.querySelector('.load-state')).toBeNull();
  });

  it('shows the profile, also when Spotify sends no followers', () => {
    TestBed.configureTestingModule({imports: [ProfileComponent], providers: TEST_PROVIDERS});
    const fixture = TestBed.createComponent(ProfileComponent);
    fixture.detectChanges();

    TestBed.inject(HttpTestingController).expectOne(`${API_URL}/user-profile`).flush({
      display_name: 'Meli', id: 'meli1', images: [], followers: null, external_urls: {spotify: 'https://open.spotify.com/user/meli1'}
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.profile-name')?.textContent).toContain('Meli');
    expect(el.querySelector('.no-image')).not.toBeNull();
  });
});
