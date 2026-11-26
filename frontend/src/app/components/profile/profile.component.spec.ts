import {TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {ProfileComponent} from './profile.component';
import {API_URL} from '../../config';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('ProfileComponent', () => {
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
