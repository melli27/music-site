import {Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {catchError, Observable, of, tap} from 'rxjs';
import {SessionService} from '../session/session.service';
import {API_URL, LOGOUT_URL, XSRF_COOKIE} from '../../config';
import {readCookie} from '../api.interceptor';
import {BASELINE_CACHE_KEY} from '../../utils/mood';

@Injectable({
  providedIn: 'root'
})
export class AuthService {

  constructor(private http: HttpClient, private session: SessionService) {}

  isAuthenticated(): Observable<boolean> {
    return this.http.get<boolean>(`${API_URL}/auth`).pipe(
      catchError(error => {
        console.error('Error checking authentication status', error);
        return of(false);
      }),
      tap(authenticated => this.session.set(authenticated))
    );
  }

  /**
   * Logout is a POST with the CSRF token. Sent as a real form submit (not XHR), so the browser
   * follows the backend's redirect to the landing page.
   */
  logout(): void {
    try {
      localStorage.removeItem(BASELINE_CACHE_KEY); // cached 6-month mood belongs to this user
    } catch {
      // storage unavailable -> nothing cached
    }

    const form = document.createElement('form');
    form.method = 'POST';
    form.action = LOGOUT_URL;
    const token = readCookie(XSRF_COOKIE);
    if (token) {
      const input = document.createElement('input');
      input.type = 'hidden';
      input.name = '_csrf';
      input.value = token;
      form.appendChild(input);
    }
    document.body.appendChild(form);
    form.submit();
  }
}
