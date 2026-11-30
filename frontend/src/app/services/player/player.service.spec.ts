import {TestBed} from '@angular/core/testing';
import {PlayerService} from './player.service';
import {SessionService} from '../session/session.service';
import {SpotifyEmbedController, SpotifyEmbedService, SpotifyPlaybackUpdate} from '../spotify/embed/spotify-embed.service';

describe('PlayerService', () => {
  let player: PlayerService;
  let controller: jasmine.SpyObj<SpotifyEmbedController>;
  let createController: jasmine.Spy;
  let listeners: Record<string, (e?: { data: SpotifyPlaybackUpdate }) => void>;

  const playback = (isPaused: boolean) =>
    listeners['playback_update']({data: {isPaused, isBuffering: false, duration: 1, position: 0}});

  beforeEach(() => {
    listeners = {};
    controller = jasmine.createSpyObj('controller', ['loadUri', 'play', 'pause', 'togglePlay', 'destroy', 'addListener']);
    (controller.addListener as jasmine.Spy).and.callFake((event: string, cb: () => void) => listeners[event] = cb);
    createController = jasmine.createSpy('createController').and.resolveTo(controller);
    TestBed.configureTestingModule({providers: [{provide: SpotifyEmbedService, useValue: {createController}}]});
    player = TestBed.inject(PlayerService);
    player.attach(document.createElement('div'));
  });

  it('creates one embed, reuses it for other tracks and toggles the loaded one', async () => {
    await player.start({id: '1'});
    expect(createController.calls.mostRecent().args[1]).toBe('spotify:track:1'); // fallback without uri
    listeners['ready']();
    playback(false);
    expect(player.activeId()).toBe('1');
    expect(player.isPlaying()).toBeTrue();

    player.play({id: '1'});
    expect(controller.togglePlay).toHaveBeenCalledTimes(1);

    await player.start({id: '2', uri: 'spotify:track:two'});
    expect(controller.loadUri).toHaveBeenCalledOnceWith('spotify:track:two');
    expect(createController).toHaveBeenCalledTimes(1);
    expect(player.activeId()).toBe('2');
  });

  it('closes, also when the session ends', async () => {
    const session = TestBed.inject(SessionService);
    session.set(true);
    await player.start({id: '1'});
    session.set(false);
    expect(controller.pause).toHaveBeenCalled();
    expect(player.visible()).toBeFalse();
    expect(player.activeId()).toBeNull();
    playback(false); // late event
    expect(player.isPlaying()).toBeFalse();
  });

  it('does not start playing when it was closed while loading', async () => {
    const loading = player.start({id: '1'});
    player.close();
    await loading;
    listeners['ready']();
    expect(controller.play).not.toHaveBeenCalled();
  });

  it('shows an error and can try again', async () => {
    spyOn(console, 'error');
    createController.and.rejectWith(new Error('blocked'));
    await player.start({id: '1'});
    expect(player.error()).toBeTrue();
    expect(player.activeId()).toBeNull();

    createController.and.resolveTo(controller);
    await player.start({id: '1'});
    expect(player.error()).toBeFalse();
    expect(player.activeId()).toBe('1');
  });
});
