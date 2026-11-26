import { Component, ElementRef, EventEmitter, NgZone, OnDestroy, Output, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SpotifyEmbedController, SpotifyEmbedService } from '../../services/spotify/embed/spotify-embed.service';

/**
 * Floating Spotify player based on the iFrame API.
 * Control it from the parent via a template reference: play(uri), toggle(), close().
 */
@Component({
  selector: 'app-mini-player',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './mini-player.component.html',
  styleUrl: './mini-player.component.scss'
})
export class MiniPlayerComponent implements OnDestroy {

  @ViewChild('embedHost', { static: true }) embedHost!: ElementRef<HTMLElement>;

  /** Emits true while playing, false while paused / stopped. */
  @Output() playingChange = new EventEmitter<boolean>();
  /** Emits when the user closes the player. */
  @Output() closed = new EventEmitter<void>();

  visible = false;
  error = false;
  private controllerPromise?: Promise<SpotifyEmbedController>;
  private controller?: SpotifyEmbedController;

  constructor(private embedService: SpotifyEmbedService,
              private zone: NgZone) {}

  ngOnDestroy() {
    this.controller?.destroy();
  }

  /** Loads the given URI and starts playback (restarts it if it is already loaded). */
  async play(uri: string) {
    this.visible = true;
    this.error = false;

    try {
      if (!this.controllerPromise) {
        // First play: create the embed, start playback once it is ready
        this.controllerPromise = this.embedService.createController(this.embedHost.nativeElement, uri);
        const controller = await this.controllerPromise;
        this.controller = controller;
        controller.addListener('ready', () => controller.play());
        controller.addListener('playback_update', e =>
          this.zone.run(() => this.playingChange.emit(!e.data.isPaused)));
      } else {
        const controller = await this.controllerPromise;
        controller.loadUri(uri);
        controller.play();
      }
    } catch (err) {
      console.error(err);
      this.controllerPromise = undefined;
      this.error = true;
    }
  }

  /** Pause / resume the current track. */
  toggle() {
    this.controller?.togglePlay();
  }

  close() {
    this.controller?.pause();
    this.visible = false;
    this.playingChange.emit(false);
    this.closed.emit();
  }
}
