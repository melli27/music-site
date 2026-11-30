import {Component, ElementRef, inject, OnDestroy, OnInit, ViewChild} from '@angular/core';
import {NgIf} from '@angular/common';
import {PlayerService} from '../../services/player/player.service';

/** Floating Spotify player (iFrame API), once in the app component. Controlled by the PlayerService. */
@Component({
  selector: 'app-mini-player',
  standalone: true,
  imports: [NgIf],
  templateUrl: './mini-player.component.html',
  styleUrl: './mini-player.component.scss'
})
export class MiniPlayerComponent implements OnInit, OnDestroy {

  @ViewChild('embedHost', {static: true}) embedHost!: ElementRef<HTMLElement>;

  readonly player = inject(PlayerService);

  ngOnInit() {
    this.player.attach(this.embedHost.nativeElement);
  }

  ngOnDestroy() {
    this.player.detach();
  }
}
