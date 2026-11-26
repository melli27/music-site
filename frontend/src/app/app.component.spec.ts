import {TestBed} from '@angular/core/testing';
import {AppComponent} from './app.component';
import {TEST_PROVIDERS} from './testing/test-providers';

describe('AppComponent', () => {
  it('renders the navbar and the router outlet', () => {
    TestBed.configureTestingModule({imports: [AppComponent], providers: TEST_PROVIDERS});
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('app-navbar')).not.toBeNull();
    expect(el.querySelector('router-outlet')).not.toBeNull();
  });
});
