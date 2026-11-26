import {Component, OnInit} from '@angular/core';
import {NgIf} from '@angular/common';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {AuthService, LOGIN_URL, LOGOUT_URL} from '../../services/auth/auth.service';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {SpotifyUser} from '../../dtos/SpotifyUser';
import {imageUrl} from '../../utils/spotify';

@Component({
  selector: 'app-menu',
  standalone: true,
  imports: [NgIf, RouterLink, RouterLinkActive],
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.scss'
})
export class NavbarComponent implements OnInit {

  readonly loginUrl = LOGIN_URL;
  readonly logoutUrl = LOGOUT_URL;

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

  //TODO store profile in service to avoid multiple calls
  getUserProfile() {
    this.spotifyService.userProfile().subscribe({
      next: (data) => {
        const user = data as SpotifyUser;
        this.username = user.display_name || '';
        this.avatarUrl = imageUrl(user.images, 64);
      },
      error: () => this.signedIn = false
    });
  }
}
