import { Injectable } from '@angular/core';

// Minimal typings for the Spotify iFrame API
// https://developer.spotify.com/documentation/embeds/references/iframe-api
export interface SpotifyPlaybackUpdate {
  isPaused: boolean;
  isBuffering: boolean;
  duration: number;
  position: number;
}

export interface SpotifyEmbedController {
  loadUri(uri: string, preferVideo?: boolean, startAt?: number): void;
  play(): void;
  pause(): void;
  resume(): void;
  togglePlay(): void;
  seek(seconds: number): void;
  destroy(): void;
  addListener(event: 'ready', cb: () => void): void;
  addListener(event: 'playback_update', cb: (e: { data: SpotifyPlaybackUpdate }) => void): void;
  removeListener(event: string, cb?: (...args: unknown[]) => void): void;
}

export interface SpotifyIFrameAPI {
  createController(
    element: HTMLElement,
    options: { uri?: string; width?: number | string; height?: number | string },
    callback: (controller: SpotifyEmbedController) => void
  ): void;
}

declare global {
  interface Window {
    onSpotifyIframeApiReady?: (api: SpotifyIFrameAPI) => void;
  }
}

const SCRIPT_SRC = 'https://open.spotify.com/embed/iframe-api/v1';

@Injectable({ providedIn: 'root' })
export class SpotifyEmbedService {
  private apiPromise?: Promise<SpotifyIFrameAPI>;

  /** Loads the iFrame API script once and resolves with the API object. */
  loadApi(): Promise<SpotifyIFrameAPI> {
    if (!this.apiPromise) {
      this.apiPromise = new Promise<SpotifyIFrameAPI>((resolve, reject) => {
        window.onSpotifyIframeApiReady = (api) => resolve(api);
        const script = document.createElement('script');
        script.src = SCRIPT_SRC;
        script.async = true;
        script.onerror = () => {
          this.apiPromise = undefined;
          reject(new Error('Failed to load Spotify iFrame API'));
        };
        document.body.appendChild(script);
      });
    }
    return this.apiPromise;
  }

  /** Creates an embed controller that replaces the given element. */
  async createController(element: HTMLElement, uri: string, height = 80): Promise<SpotifyEmbedController> {
    const api = await this.loadApi();
    return new Promise(resolve => {
      api.createController(element, { uri, width: '100%', height }, resolve);
    });
  }
}
