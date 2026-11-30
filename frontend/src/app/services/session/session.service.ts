import {Injectable} from '@angular/core';
import {BehaviorSubject, distinctUntilChanged} from 'rxjs';

/** Whether the user is logged in, as far as the last backend answer told us. Shared by navbar, auth check and interceptor. */
@Injectable({
  providedIn: 'root'
})
export class SessionService {

  private readonly state = new BehaviorSubject(false);
  readonly signedIn$ = this.state.pipe(distinctUntilChanged());

  set(signedIn: boolean) {
    this.state.next(signedIn);
  }
}
