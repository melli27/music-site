import {TestBed} from '@angular/core/testing';
import {HomeComponent} from './home.component';
import {LOGIN_URL} from '../../config';

describe('HomeComponent', () => {
  it('links the login button to the Spotify login', () => {
    TestBed.configureTestingModule({imports: [HomeComponent]});
    const fixture = TestBed.createComponent(HomeComponent);
    fixture.detectChanges();
    const links = [...(fixture.nativeElement as HTMLElement).querySelectorAll('a')].map(a => a.getAttribute('href'));
    expect(links).toContain(LOGIN_URL);
  });
});
