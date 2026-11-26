import {CanActivateFn, Router} from '@angular/router';
import {inject} from '@angular/core';
import {map} from 'rxjs';
import {AuthService} from '../auth/auth.service';

/** Only logged-in users; everyone else is sent to the landing page. */
export const authGuard: CanActivateFn = () => {
  const router = inject(Router);
  // isAuthenticated() never errors (returns false instead)
  return inject(AuthService).isAuthenticated().pipe(
    map(authenticated => authenticated || router.createUrlTree(['']))
  );
};
