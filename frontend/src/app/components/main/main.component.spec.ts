import {signal} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {MainComponent} from './main.component';
import {PlayerService} from '../../services/player/player.service';
import {API_URL} from '../../config';
import {BASELINE_CACHE_KEY} from '../../utils/mood';
import {bulkResponse, features, TEST_PROVIDERS, track} from '../../testing/test-providers';

describe('MainComponent', () => {
  let fixture: ComponentFixture<MainComponent>;
  let component: MainComponent;
  let backend: HttpTestingController;

  const recent = (ids: string[]) => ({
    items: ids.map(id => ({track: track(id), played_at: new Date().toISOString(), context: null}))
  });

  beforeEach(() => {
    localStorage.removeItem(BASELINE_CACHE_KEY);
    TestBed.configureTestingModule({imports: [MainComponent], providers: TEST_PROVIDERS});
    fixture = TestBed.createComponent(MainComponent);
    component = fixture.componentInstance;
    backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => localStorage.removeItem(BASELINE_CACHE_KEY));

  it('explains when the mood analysis fails', () => {
    spyOn(console, 'error');
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(recent(['1']));
    backend.expectOne(`${API_URL}/freqblog/bulk`).flush(null, {status: 502, statusText: 'Bad Gateway'});
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('load the mood analysis');
  });

  function flushProfileAndMonthStats() {
    backend.expectOne(`${API_URL}/user-profile`).flush({display_name: 'Meli', images: []});
    backend.expectOne(r => r.url.endsWith('/stats/top-artists')).flush({items: []});
    backend.expectOne(r => r.url.endsWith('/stats/top-tracks') && r.params.get('limit') === '20').flush({items: []});
  }

  it('shows the recent mood first and adds the comparison when the 6-month average arrives', () => {
    flushProfileAndMonthStats();
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(recent(['1', '2']));
    const baselineTracks = backend.expectOne(r => r.url.endsWith('/stats/top-tracks') && r.params.get('limit') === '50');

    // FreqBlog for the 2 recent tracks
    const bulks = backend.match(`${API_URL}/freqblog/bulk`);
    expect(bulks.length).toBe(1);
    expect(bulks[0].request.body.length).toBe(2);
    bulks[0].flush(bulkResponse([features({energy: 0.3}), features({energy: 0.3})]));

    expect(component.moodLoading).toBeFalse();
    expect(component.mood?.bars[0].value).toBe(30);
    expect(component.mood?.summary).toBe('No 6-month average available to compare with.');

    // 6-month average arrives
    baselineTracks.flush({items: [track('9')]});
    backend.expectOne(`${API_URL}/freqblog/bulk`).flush(bulkResponse([features({energy: 0.7})]));

    expect(component.mood?.summary).toBe('A lot less energy than your 6-month average.');
    expect(localStorage.getItem(BASELINE_CACHE_KEY)).not.toBeNull(); // cached for the next visit
    backend.verify();
  });

  it('uses one request for the recently played list and the mood', () => {
    flushProfileAndMonthStats();
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(recent(['1']));
    expect(component.recentTracks.length).toBe(1);
    backend.expectNone(r => r.url.endsWith('/stats/recent-tracks'));
  });

  it('shows no mood when FreqBlog knows none of the tracks', () => {
    flushProfileAndMonthStats();
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(recent(['1']));
    backend.expectOne(`${API_URL}/freqblog/bulk`).flush(bulkResponse([null]));
    expect(component.mood).toBeNull();
    expect(component.moodLoading).toBeFalse();
  });

  it('takes the top genre from the top 20 tracks, after the mood lookups', () => {
    spyOn(console, 'error');
    backend.expectOne(r => r.url.endsWith('/stats/top-artists'))
      .flush({items: [{name: 'A', genres: ['artist genre'], images: []}]});
    backend.expectOne(r => r.url.endsWith('/stats/top-tracks') && r.params.get('limit') === '20')
      .flush({items: [track('5'), track('6')]});
    expect(component.quick[1].value).toBe('Song 5'); // shown without waiting for the genre
    backend.expectNone(`${API_URL}/freqblog/bulk`);

    // also goes on when the mood fails
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(null, {status: 502, statusText: 'Bad Gateway'});
    backend.expectOne(r => r.url.endsWith('/stats/top-tracks') && r.params.get('limit') === '50').flush({items: []});
    const req = backend.expectOne(`${API_URL}/freqblog/bulk`);
    expect(req.request.body.length).toBe(2);
    req.flush(bulkResponse([features({}), features({})], [{name: 'Dream Pop', percent: 100}]));
    expect(component.quick[2].value).toBe('Dream Pop');
  });

  it('highlights one card per song, also when it was started on another page', () => {
    const player = TestBed.inject(PlayerService);
    const active = signal<string | null>('1');
    Object.defineProperty(player, 'activeId', {value: active});
    const start = spyOn(player, 'start');
    const toggle = spyOn(player, 'play');
    backend.expectOne(r => r.url.endsWith('/stats/recent-tracks')).flush(recent(['2', '1', '1']));
    const highlighted = () => [0, 1, 2].filter(i => component.isActive(i));
    expect(highlighted()).toEqual([1]);

    component.playTrack(component.recentTracks[2], 2);
    expect(start).toHaveBeenCalledTimes(1);
    expect(highlighted()).toEqual([2]);

    component.playTrack(component.recentTracks[2], 2);
    expect(toggle).toHaveBeenCalledTimes(1);
    active.set(null);
    expect(highlighted()).toEqual([]);
  });

  it('formats how long ago a track was played', () => {
    const now = Date.parse('2026-11-26T12:00:00Z');
    expect(component.timeAgo('2026-11-26T11:59:40Z', now)).toBe('just now');
    expect(component.timeAgo('2026-11-26T11:15:00Z', now)).toBe('45 min ago');
    expect(component.timeAgo('2026-11-26T09:00:00Z', now)).toBe('3 hr ago');
    expect(component.timeAgo('2026-11-24T12:00:00Z', now)).toBe('2 d ago');
    expect(component.timeAgo(null, now)).toBe('');
  });
});
