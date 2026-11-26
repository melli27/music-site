import {Component, OnInit} from '@angular/core';
import {NgIf} from '@angular/common';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {AuthService} from '../../services/auth/auth.service';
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

  constructor(private authService: AuthService,
              private spotifyService: SpotifyService) {
  }

  ngOnInit() {
    this.authService.isAuthenticated().subscribe(authenticated => {
      this.signedIn = authenticated;
      if (authenticated) {
        this.getUserProfile();
      }
    });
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
      error: () => this.signedIn = false
    });
  }
}
