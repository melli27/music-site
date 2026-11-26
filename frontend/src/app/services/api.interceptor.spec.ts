import {TestBed} from '@angular/core/testing';
import {HttpClient} from '@angular/common/http';
import {HttpTestingController} from '@angular/common/http/testing';
import {Router} from '@angular/router';
import {API_URL, XSRF_COOKIE, XSRF_HEADER} from '../config';
import {readCookie} from './api.interceptor';
import {TEST_PROVIDERS} from '../testing/test-providers';

describe('apiInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({providers: TEST_PROVIDERS});
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    document.cookie = `${XSRF_COOKIE}=token-123; path=/`;
  });

  afterEach(() => {
    backend.verify();
    document.cookie = `${XSRF_COOKIE}=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT`;
  });

  it('sends credentials to the backend', () => {
    http.get(`${API_URL}/auth`).subscribe();
    const req = backend.expectOne(`${API_URL}/auth`);
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.has(XSRF_HEADER)).toBeFalse(); // GET needs no CSRF token
    req.flush(true);
  });

  it('adds the CSRF token to POST requests', () => {
    http.post(`${API_URL}/freqblog/bulk`, []).subscribe();
    const req = backend.expectOne(`${API_URL}/freqblog/bulk`);
    expect(req.request.headers.get(XSRF_HEADER)).toBe('token-123');
    req.flush({});
  });

  it('leaves other hosts alone', () => {
    http.post('https://example.com/x', {}).subscribe();
    const req = backend.expectOne('https://example.com/x');
    expect(req.request.withCredentials).toBeFalse();
    expect(req.request.headers.has(XSRF_HEADER)).toBeFalse();
    req.flush({});
  });

  it('goes to the landing page on 401', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate');
    let failed = false;
    http.get(`${API_URL}/stats/top-tracks`).subscribe({error: () => failed = true});
    backend.expectOne(`${API_URL}/stats/top-tracks`).flush(null, {status: 401, statusText: 'Unauthorized'});
    expect(navigate).toHaveBeenCalledWith(['']);
    expect(failed).toBeTrue(); // the caller still gets the error
  });

  it('reads cookies by exact name', () => {
    document.cookie = `OTHER-${XSRF_COOKIE}=nope; path=/`;
    expect(readCookie(XSRF_COOKIE)).toBe('token-123');
    expect(readCookie('MISSING')).toBeNull();
    document.cookie = `OTHER-${XSRF_COOKIE}=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT`;
  });
});
