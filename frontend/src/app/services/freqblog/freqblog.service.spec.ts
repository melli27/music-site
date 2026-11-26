import {TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {FreqblogService} from './freqblog.service';
import {API_URL} from '../../config';
import {TEST_PROVIDERS, track} from '../../testing/test-providers';

describe('FreqblogService', () => {
  let service: FreqblogService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({providers: TEST_PROVIDERS});
    service = TestBed.inject(FreqblogService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('sends name, first artist and ISRC of each Spotify track', () => {
    service.bulkLookupSpotifyTracks([
      track('1'),
      track('2', {external_ids: {isrc: '', ean: null, upc: null}})
    ]).subscribe();

    const req = backend.expectOne(`${API_URL}/freqblog/bulk`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual([
      {track: 'Song 1', artist: 'Artist', isrc: 'ISRC1'},
      {track: 'Song 2', artist: 'Artist', isrc: undefined} // empty ISRC -> name lookup
    ]);
    req.flush({results: []});
  });
});
