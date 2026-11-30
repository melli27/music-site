import {Injectable, NgZone, signal} from '@angular/core';
import {SpotifyEmbedController, SpotifyEmbedService} from '../spotify/embed/spotify-embed.service';
import {SessionService} from '../session/session.service';

/** What can be played; Spotify and suggested tracks both fit. */
export interface PlayableTrack {
  id: string;
  uri?: string | null;
}

/** The one Spotify player of the app. It lives outside the pages, so music continues when the page changes. */
@Injectable({
  providedIn: 'root'
})
export class PlayerService {

  private readonly active = signal<string | null>(null);
  private readonly playing = signal(false);
  private readonly open = signal(false);
  private readonly failed = signal(false);

  /** id of the loaded track, null if there is none */
  readonly activeId = this.active.asReadonly();
  readonly isPlaying = this.playing.asReadonly();
  readonly visible = this.open.asReadonly();
  readonly error = this.failed.asReadonly();

  private host?: HTMLElement;
  private controllerPromise?: Promise<SpotifyEmbedController>;
  private controller?: SpotifyEmbedController;

  constructor(private embedService: SpotifyEmbedService, private zone: NgZone, session: SessionService) {
    // logged out or session expired
    session.signedIn$.subscribe(signedIn => {
      if (!signedIn && this.open()) this.close();
    });
  }

  /** Called once by the mini player: the element the Spotify embed replaces. */
  attach(host: HTMLElement) {
    this.host = host;
  }

  detach() {
    this.close();
    this.controller?.destroy();
    this.controller = undefined;
    this.controllerPromise = undefined;
    this.host = undefined;
  }

  /** Plays the track, or pauses / resumes it if it is already loaded. */
  play(track: PlayableTrack) {
    if (this.active() !== null && track.id === this.active()) {
      this.controller?.togglePlay();
    } else {
      void this.start(track);
    }
  }

  /** Plays the track from the beginning, even if it is already loaded. */
  async start(track: PlayableTrack) {
    const uri = track.uri || (track.id ? `spotify:track:${track.id}` : null);
    if (!uri || !this.host) return;
    this.active.set(track.id);
    this.playing.set(false);
    this.open.set(true);
    this.failed.set(false);

    try {
      if (!this.controllerPromise) {
        // First play: create the embed, start playback once it is ready
        this.controllerPromise = this.embedService.createController(this.host, uri);
        const controller = await this.controllerPromise;
        this.controller = controller;
        controller.addListener('ready', () => {
          if (this.open()) controller.play(); // closed while loading
        });
        controller.addListener('playback_update', e =>
          this.zone.run(() => this.playing.set(this.open() && !e.data.isPaused)));
      } else {
        const controller = await this.controllerPromise;
        // closed, or another track was clicked, while the embed was loading
        if (!this.open() || this.active() !== track.id) return;
        controller.loadUri(uri);
        controller.play();
      }
    } catch (err) {
      console.error(err);
      this.controllerPromise = undefined;
      this.active.set(null); // the next click tries again
      this.failed.set(true);
    }
  }

  close() {
    this.controller?.pause();
    this.active.set(null);
    this.playing.set(false);
    this.open.set(false);
  }
}
