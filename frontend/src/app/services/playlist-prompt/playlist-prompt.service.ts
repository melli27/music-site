import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../../config';
import { SavedPlaylist, SuggestionRequest, Suggestions } from '../../dtos/PlaylistPrompt';

/** Playlist per prompt: Gemini suggests songs in the backend, which looks them up on Spotify. */
@Injectable({
  providedIn: 'root'
})
export class PlaylistPromptService {

  constructor(private http: HttpClient) {
  }

  suggest(request: SuggestionRequest): Observable<Suggestions> {
    return this.http.post<Suggestions>(`${API_URL}/playlist-prompt/suggestions`, request);
  }

  /** Creates a private playlist in the user's Spotify account, or updates {@code playlistId} if set. */
  save(name: string, prompt: string, uris: string[], playlistId: string | null): Observable<SavedPlaylist> {
    return this.http.post<SavedPlaylist>(`${API_URL}/playlist-prompt/playlists`, { name, prompt, uris, playlistId });
  }
}
