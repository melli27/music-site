import {Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';
import {API_URL} from '../../config';
import {MusicProfile} from '../../dtos/MusicProfile';

/** AI music profile (written by Gemini in the backend, saved per user). */
@Injectable({
  providedIn: 'root'
})
export class MusicProfileService {

  constructor(private http: HttpClient) {
  }

  /** Saved profile; the backend generates one on the first call. */
  get(): Observable<MusicProfile> {
    return this.http.get<MusicProfile>(`${API_URL}/music-profile`);
  }

  /** Writes a new profile from the current listening data. */
  regenerate(): Observable<MusicProfile> {
    return this.http.post<MusicProfile>(`${API_URL}/music-profile/regenerate`, null);
  }
}
