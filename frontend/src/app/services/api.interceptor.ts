import {HttpErrorResponse, HttpInterceptorFn} from '@angular/common/http';
import {inject} from '@angular/core';
import {Router} from '@angular/router';
import {catchError, throwError} from 'rxjs';
import {SessionService} from './session/session.service';
import {API_URL, XSRF_COOKIE, XSRF_HEADER} from '../config';

const SAFE_METHODS = ['GET', 'HEAD', 'OPTIONS'];

/** Reads a cookie by name, null if it isn't set. */
export function readCookie(name: string): string | null {
  const match = document.cookie.split('; ').find(c => c.startsWith(`${name}=`));
  return match ? decodeURIComponent(match.substring(name.length + 1)) : null;
}

/**
 * For backend calls only:
 * - sends the session cookie (withCredentials)
 * - adds the CSRF token to state-changing requests (Angular's built-in XSRF support skips absolute URLs)
 * - on 401 (session expired) goes back to the landing page
 */
export const apiInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(API_URL)) {
    return next(req);
  }

  let request = req.clone({withCredentials: true});
  const token = readCookie(XSRF_COOKIE);
  if (token && !SAFE_METHODS.includes(req.method)) {
    request = request.clone({setHeaders: {[XSRF_HEADER]: token}});
  }

  const router = inject(Router);
  const session = inject(SessionService);
  return next(request).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        session.set(false);
        router.navigate(['']);
      }
      return throwError(() => error);
    })
  );
};
