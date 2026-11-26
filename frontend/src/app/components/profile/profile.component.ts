import {Component} from '@angular/core';
import {AsyncPipe, NgForOf, NgIf} from '@angular/common';
import {SpotifyService} from '../../services/spotify/spotify.service';

@Component({
  selector: 'app-profile',
  imports: [NgIf, NgForOf, AsyncPipe],
  templateUrl: './profile.component.html',
  standalone: true,
  styleUrl: './profile.component.scss'
})
export class ProfileComponent {

  readonly profile$;

  constructor(spotifyService: SpotifyService) {
    this.profile$ = spotifyService.profile$;
  }
}
