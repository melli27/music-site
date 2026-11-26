import {Component} from '@angular/core';
import {NgClass, NgFor, NgIf} from '@angular/common';
import {LOGIN_URL} from '../../config';
import {SAMPLE_MOOD} from '../../mocks/mood.mock';

/** Landing page for users that are not logged in. */
@Component({
  selector: 'app-home',
  standalone: true,
  imports: [NgFor, NgIf, NgClass],
  templateUrl: './home.component.html',
  styleUrl: './home.component.scss'
})
export class HomeComponent {

  readonly loginUrl = LOGIN_URL;
  readonly mood = SAMPLE_MOOD;

  readonly sampleArtists = [
    {name: 'Olivia Rodrigo', image: 'assets/Olivia.jpg'},
    {name: 'Billie Eilish', image: 'assets/billie.jpg'},
    {name: 'Lady Gaga', image: 'assets/ladygaga.jpg'}
  ];

  readonly features = [
    {title: 'Recently played', text: 'Your latest tracks in one row, playable right here.', icon: 'bi-music-note-beamed'},
    {title: 'Top artists and tracks', text: 'Who and what is on top for you, for any time range.', icon: 'bi-graph-up'},
    {title: 'Mood analysis', text: 'How energetic, upbeat or calm your listening is right now.', icon: 'bi-speedometer2'},
    {title: 'Your music profile', text: 'An AI describes your taste based on your artists, tracks and genres.', icon: 'bi-stars', soon: true},
    {title: 'Playlists per prompt', text: 'Type Techno for Saturday night, 130 BPM” and get a ready-made playlist.', icon: 'bi-list-stars', soon: true}
  ];

  readonly steps = [
    {title: 'Log in with Spotify', text: 'You confirm once which data we are allowed to read.'},
    {title: 'We analyse', text: 'Top lists, genres and mood are calculated from your listening history.'},
    {title: 'Explore and save', text: 'Play tracks, compare time ranges and save playlists.'}
  ];
}
