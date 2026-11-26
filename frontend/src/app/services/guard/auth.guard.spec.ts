import {TestBed} from '@angular/core/testing';
import {ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree} from '@angular/router';
import {Observable, of} from 'rxjs';
import {authGuard} from './auth.guard';
import {AuthService} from '../auth/auth.service';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('authGuard', () => {
  function run(authenticated: boolean): boolean | UrlTree {
    TestBed.configureTestingModule({
      providers: [...TEST_PROVIDERS, {provide: AuthService, useValue: {isAuthenticated: () => of(authenticated)}}]
    });
    let result: boolean | UrlTree | undefined;
    TestBed.runInInjectionContext(() =>
      (authGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot) as Observable<boolean | UrlTree>)
        .subscribe(r => result = r));
    return result!;
  }

  it('lets logged-in users through', () => {
    expect(run(true)).toBeTrue();
  });

  it('sends everyone else to the landing page', () => {
    const result = run(false);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/');
  });
});
