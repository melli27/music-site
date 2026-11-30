import {ComponentFixture, TestBed} from '@angular/core/testing';
import {HttpTestingController} from '@angular/common/http/testing';
import {StatsComponent} from './stats.component';
import {TimeRange} from '../../dtos/TimeRange';
import {bulkResponse, features, TEST_PROVIDERS, track} from '../../testing/test-providers';

describe('StatsComponent', () => {
  let fixture: ComponentFixture<StatsComponent>;
  let component: StatsComponent;
  let backend: HttpTestingController;

  const artistsReq = (range: TimeRange) =>
    backend.expectOne(r => r.url.endsWith('/stats/top-artists') && r.params.get('timeRange') === range);
  const tracksReq = (range: TimeRange) =>
    backend.expectOne(r => r.url.endsWith('/stats/top-tracks') && r.params.get('timeRange') === range);

  beforeEach(() => {
    TestBed.configureTestingModule({imports: [StatsComponent], providers: TEST_PROVIDERS});
    fixture = TestBed.createComponent(StatsComponent);
    component = fixture.componentInstance;
    backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  it('loads artists, tracks and their audio features for the selected range', () => {
    artistsReq(TimeRange.SHORT_TERM).flush({items: [{name: 'A', genres: ['pop'], images: []}]});
    tracksReq(TimeRange.SHORT_TERM).flush({items: [track('1'), track('2')]});
    backend.expectOne(r => r.url.endsWith('/freqblog/bulk')).flush(bulkResponse([
      features({energy: 0.8}),
      features({energy: 0.4})
    ], [{name: 'Pop', percent: 60}, {name: 'Rock', percent: 30}]));
    fixture.detectChanges();

    expect(component.artists().length).toBe(1);
    expect(component.mood()?.bars[0].value).toBe(60);
    expect(component.genres().map(g => g.name)).toEqual(['Pop', 'Rock']);
    expect(component.genres().map(g => g.width)).toEqual([100, 50]);
    expect(component.moodLoading()).toBeFalse();
    backend.verify();
  });

  it('explains failures and loads everything again on retry', () => {
    spyOn(console, 'error');
    const el: HTMLElement = fixture.nativeElement;
    artistsReq(TimeRange.SHORT_TERM).flush(null, {status: 502, statusText: 'Bad Gateway'});
    tracksReq(TimeRange.SHORT_TERM).flush(null, {status: 502, statusText: 'Bad Gateway'});
    fixture.detectChanges();
    expect(el.textContent).toContain('load your top artists');
    expect(el.textContent).toContain('load your top tracks');
    expect(el.textContent).not.toContain('No mood data');

    (el.querySelector('.load-error button') as HTMLButtonElement).click();
    fixture.detectChanges();
    artistsReq(TimeRange.SHORT_TERM).flush({items: []});
    tracksReq(TimeRange.SHORT_TERM).flush({items: []});
    fixture.detectChanges();
    expect(el.querySelector('.load-error')).toBeNull();
    backend.verify();
  });

  it('still shows the tracks when only the audio features fail', () => {
    spyOn(console, 'error');
    artistsReq(TimeRange.SHORT_TERM).flush({items: []});
    tracksReq(TimeRange.SHORT_TERM).flush({items: [track('1')]});
    backend.expectOne(r => r.url.endsWith('/freqblog/bulk')).flush(null, {status: 502, statusText: 'Bad Gateway'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Song 1');
    expect(fixture.nativeElement.textContent).toContain('load the mood analysis');
  });

  it('drops responses of a range the user already switched away from', () => {
    const oldArtists = artistsReq(TimeRange.SHORT_TERM);
    const oldTracks = tracksReq(TimeRange.SHORT_TERM);

    component.setRange(TimeRange.LONG_TERM);
    fixture.detectChanges();
    artistsReq(TimeRange.LONG_TERM).flush({items: [{name: 'New', genres: [], images: []}]});

    expect(oldArtists.cancelled).toBeTrue();
    expect(oldTracks.cancelled).toBeTrue();
    expect(component.artists()[0].name).toBe('New');
    tracksReq(TimeRange.LONG_TERM).flush({items: []});
    backend.verify();
  });
});
