import {TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {AuthService} from './auth.service';
import {API_URL} from '../../config';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('AuthService', () => {
  let service: AuthService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({providers: TEST_PROVIDERS});
    service = TestBed.inject(AuthService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('returns the backend answer', () => {
    let result: boolean | undefined;
    service.isAuthenticated().subscribe(r => result = r);
    backend.expectOne(`${API_URL}/auth`).flush(true);
    expect(result).toBeTrue();
  });

  it('returns false instead of failing when the backend is down', () => {
    spyOn(console, 'error');
    let result: boolean | undefined;
    service.isAuthenticated().subscribe(r => result = r);
    backend.expectOne(`${API_URL}/auth`).error(new ProgressEvent('error'));
    expect(result).toBeFalse();
  });
});
