import {TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {SpotifyService} from './spotify.service';
import {API_URL} from '../../config';
import {TimeRange} from '../../dtos/TimeRange';
import {TEST_PROVIDERS} from '../../testing/test-providers';

describe('SpotifyService', () => {
  let service: SpotifyService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({providers: TEST_PROVIDERS});
    service = TestBed.inject(SpotifyService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('loads the profile only once for all subscribers', () => {
    const names: string[] = [];
    service.profile$.subscribe(u => names.push(u.display_name));
    service.profile$.subscribe(u => names.push(u.display_name));

    backend.expectOne(`${API_URL}/user-profile`).flush({display_name: 'Meli'});
    service.profile$.subscribe(u => names.push(u.display_name)); // late subscriber gets the cached value

    expect(names).toEqual(['Meli', 'Meli', 'Meli']);
  });

  it('retries the profile after an error', () => {
    service.profile$.subscribe({error: () => undefined});
    backend.expectOne(`${API_URL}/user-profile`).flush(null, {status: 500, statusText: 'Error'});

    service.profile$.subscribe();
    backend.expectOne(`${API_URL}/user-profile`).flush({display_name: 'Meli'});
  });

  it('requests top tracks with time range and paging', () => {
    service.getTopTracks(20, 5, TimeRange.MEDIUM_TERM).subscribe();
    const req = backend.expectOne(r => r.url === `${API_URL}/stats/top-tracks`);
    expect(req.request.params.get('timeRange')).toBe('medium_term');
    expect(req.request.params.get('limit')).toBe('20');
    expect(req.request.params.get('offset')).toBe('5');
    req.flush({items: []});
  });

  it('requests top artists and recent tracks', () => {
    service.getTopArtists(5, 0, TimeRange.SHORT_TERM).subscribe();
    service.getRecentTracks(10).subscribe();

    expect(backend.expectOne(r => r.url === `${API_URL}/stats/top-artists`).request.params.get('timeRange'))
      .toBe('short_term');
    const recent = backend.expectOne(r => r.url === `${API_URL}/stats/recent-tracks`);
    expect(recent.request.params.get('limit')).toBe('10');
    expect(recent.request.params.get('after')).toBe('0');
  });
});
