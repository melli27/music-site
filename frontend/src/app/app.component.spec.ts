import {TestBed} from '@angular/core/testing';
import {AppComponent} from './app.component';
import {TEST_PROVIDERS} from './testing/test-providers';

describe('AppComponent', () => {
  it('renders the navbar, the router outlet and one player', () => {
    TestBed.configureTestingModule({imports: [AppComponent], providers: TEST_PROVIDERS});
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('app-navbar')).not.toBeNull();
    expect(el.querySelector('router-outlet')).not.toBeNull();
    expect(el.querySelectorAll('app-mini-player').length).toBe(1);
  });
});
