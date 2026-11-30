import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import {MiniPlayerComponent} from './components/mini-player/mini-player.component';
import {NavbarComponent} from './components/navbar/navbar.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, NavbarComponent, MiniPlayerComponent],
  templateUrl: './app.component.html',
  standalone: true,
  styleUrl: './app.component.scss'
})
export class AppComponent {
}
