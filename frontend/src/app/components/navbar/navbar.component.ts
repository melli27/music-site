import {Component, DestroyRef, inject, OnInit} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {NgIf} from '@angular/common';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {AuthService} from '../../services/auth/auth.service';
import {SessionService} from '../../services/session/session.service';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {LOGIN_URL} from '../../config';
import {imageUrl} from '../../utils/spotify';

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [NgIf, RouterLink, RouterLinkActive],
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.scss'
})
export class NavbarComponent implements OnInit {

  readonly loginUrl = LOGIN_URL;

  signedIn = false;
  menuOpen = false;
  username = '';
  avatarUrl: string | null = null;

  private readonly destroyRef = inject(DestroyRef);

  constructor(private authService: AuthService,
              private session: SessionService,
              private spotifyService: SpotifyService) {
  }

  ngOnInit() {
    // also changes later: the interceptor reports an expired session
    this.session.signedIn$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(signedIn => {
      this.signedIn = signedIn;
      this.menuOpen = false;
      if (signedIn) {
        this.getUserProfile();
      }
    });
    this.authService.isAuthenticated().subscribe();
  }

  /**
   * Called from the link's click handler: the menu closes on click, which removes the link
   * from the DOM before the browser would follow its href.
   */
  logout(event: Event) {
    event.preventDefault();
    this.authService.logout();
  }

  private getUserProfile() {
    this.spotifyService.profile$.subscribe({
      next: (user) => {
        this.username = user.display_name || '';
        this.avatarUrl = imageUrl(user.images, 64);
      },
      error: error => console.error(error) // still logged in; an expired session is handled by the interceptor
    });
  }
}
