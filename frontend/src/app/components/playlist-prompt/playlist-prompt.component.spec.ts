import {ComponentFixture, TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {PlaylistPromptComponent} from './playlist-prompt.component';
import {SuggestedTrack, SuggestionRequest} from '../../dtos/PlaylistPrompt';
import {TEST_PROVIDERS} from '../../testing/test-providers';

function suggested(id: string, known = false): SuggestedTrack {
  return {id, uri: `spotify:track:${id}`, name: `Song ${id}`, artist: 'Artist', imageUrl: null, durationMs: 180000, known};
}

describe('PlaylistPromptComponent', () => {
  let fixture: ComponentFixture<PlaylistPromptComponent>;
  let component: PlaylistPromptComponent;
  let backend: HttpTestingController;

  const suggestReq = () => backend.expectOne(r => r.url.endsWith('/playlist-prompt/suggestions'));

  beforeEach(() => {
    TestBed.configureTestingModule({imports: [PlaylistPromptComponent], providers: TEST_PROVIDERS});
    fixture = TestBed.createComponent(PlaylistPromptComponent);
    component = fixture.componentInstance;
    backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();

    component.prompt = '  Jazz for Saturday  ';
    component.generate();
    const req = suggestReq();
    expect(req.request.body).toEqual(jasmine.objectContaining<SuggestionRequest>(
      {prompt: 'Jazz for Saturday', count: 20, useTaste: true, familiarity: 'MIX', current: [], removed: []}));
    req.flush({name: 'Saturday Jazz', detected: [{label: 'Genre', value: 'Jazz'}],
      tracks: [suggested('1', true), suggested('2'), suggested('3')]});
    fixture.detectChanges();
  });

  it('shows the suggested playlist with the known label', () => {
    const el: HTMLElement = fixture.nativeElement;
    expect(component.name()).toBe('Saturday Jazz');
    expect(component.minutes()).toBe(9);
    expect(el.querySelectorAll('.tracks .name').length).toBe(3);
    expect(el.querySelectorAll('.known').length).toBe(1);
    backend.verify();
  });

  it('removes tracks and never asks for them again; "more" appends', () => {
    component.remove(component.tracks()[1]);
    expect(component.tracks().map(t => t.id)).toEqual(['1', '3']);

    component.more();
    const req = suggestReq();
    expect(req.request.body.count).toBe(10);
    expect(req.request.body.current.length).toBe(2);
    expect(req.request.body.removed).toEqual([{name: 'Song 2', artist: 'Artist'}]);
    req.flush({name: 'Other name', detected: [], tracks: [suggested('3'), suggested('4')]});

    expect(component.tracks().map(t => t.id)).toEqual(['1', '3', '4']);
    expect(component.name()).toBe('Saturday Jazz');
    backend.verify();
  });

  it('refining keeps the original prompt and replaces the list', () => {
    component.refineText = 'darker';
    component.refine();
    const req = suggestReq();
    expect(req.request.body.prompt).toBe('Jazz for Saturday');
    expect(req.request.body.refinements).toEqual(['darker']);
    req.flush({name: 'Dark Jazz', detected: [], tracks: [suggested('9')]});

    expect(component.tracks().map(t => t.id)).toEqual(['9']);
    expect(component.refineText).toBe('');
    backend.verify();
  });

  const saveReq = () => backend.expectOne(r => r.url.endsWith('/playlist-prompt/playlists'));

  it('saves edits to the same playlist, a new prompt to a new one', () => {
    component.save();
    const first = saveReq();
    expect(first.request.body.playlistId).toBeNull();
    first.flush({id: 'p1', url: 'https://open.spotify.com/playlist/p1'});

    component.remove(component.tracks()[0]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Update in Spotify');
    component.save();
    const second = saveReq();
    expect(second.request.body.playlistId).toBe('p1');
    second.flush({id: 'p1', url: 'https://open.spotify.com/playlist/p1'});

    component.generate();
    suggestReq().flush({name: 'Other', detected: [], tracks: [suggested('7')]});
    component.save();
    expect(saveReq().request.body.playlistId).toBeNull();
  });

  it('fills the empty playlist when adding the songs failed', () => {
    component.save();
    saveReq().flush({code: 'PLAYLIST_INCOMPLETE', playlistId: 'p1'}, {status: 502, statusText: 'Bad Gateway'});
    expect(component.error()?.text).toContain('Save again');

    component.save();
    expect(saveReq().request.body.playlistId).toBe('p1');
  });

  it('creates the playlist in Spotify and explains a missing permission', () => {
    component.save();
    const first = backend.expectOne(r => r.url.endsWith('/playlist-prompt/playlists'));
    expect(first.request.body.uris).toEqual(['spotify:track:1', 'spotify:track:2', 'spotify:track:3']);
    first.flush({}, {status: 403, statusText: 'Forbidden'});
    expect(component.error()?.text).toContain('log in again');

    component.save();
    backend.expectOne(r => r.url.endsWith('/playlist-prompt/playlists'))
      .flush({id: 'p1', url: 'https://open.spotify.com/playlist/p1'});
    expect(component.saved()?.id).toBe('p1');
    backend.verify();
  });
});
