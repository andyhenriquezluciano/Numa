import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { test } from 'node:test';
import assert from 'node:assert/strict';

const read = path => readFileSync(new URL(`../${path}`, import.meta.url), 'utf8').replaceAll('\r\n', '\n');
const picker = read('app/qml/components/PlaylistPicker.qml');
const titleFunction = picker.match(/function targetTitle\(target\) \{[\s\S]*?\n    \}/)[0];
const localFunction = picker.match(/function targetIsLocal\(target\) \{[\s\S]*?\n    \}/)[0];

test('confirmation actions inherit the shared glass button style', () => {
    const body = read('app/qml/components/settings/ConfirmDialogBody.ui.qml');
    assert.match(body, /SettingsButton\s*\{\s*id: confirm\s*text: body.confirmText\s*\}/);
    assert.doesNotMatch(body, /#c9705f|#d98273/);
});

test('system playlist titles are translated without translating custom titles', () => {
    for (const title of ['Liked Music', 'Liked songs', 'Your Likes', 'Prueba']) {
        const value = runInNewContext(`${titleFunction}; targetTitle(target)`, {
            target: { id: 'PLcustom', title }, qsTr: () => 'Música que te gusta',
        });
        assert.equal(value, title === 'Prueba' ? title : 'Música que te gusta');
    }
});

test('playlist origin comes from its identity, never from its display title', () => {
    for (const [target, local] of [
        [{ id: 'local-playlist:123', title: 'Prueba' }, true],
        [{ id: 'PL123', title: 'Prueba' }, false],
        [{ id: '123', source: 'local', title: 'Prueba' }, true],
    ]) {
        assert.equal(runInNewContext(`${localFunction}; targetIsLocal(target)`, {
            root: { localTrack: false }, target,
        }), local);
    }
});

test('contextual removal targets the selected row, not the currently playing song', () => {
    const menu = read('app/qml/components/MediaMenu.qml');
    assert.match(menu, /onTriggered: NumaLibrary.removeLike\(root.media\)/);
    assert.match(menu, /root.isSong && root.likedPlaylist && !root.isLocalSong/);
    assert.match(menu, /NumaLibrary.removeFromPlaylist\(root.media, root.removablePlaylistId/);
    const view = read('app/qml/views/playlist/PlaylistView.qml');
    assert.match(view, /shareVisible: false/);
    assert.match(view, /likedPlaylist: root.isLikedPlaylist/);
});

test('sidebar sorts local playlists first and saved episodes last', () => {
    const source = read('app/qml/components/home/NavigationSidebar.qml');
    const rankFunction = source.match(/function playlistRank\(playlist\) \{[\s\S]*?\n    \}/)[0];
    const identity = source.match(/function playlistIdentity\(playlist\) \{[\s\S]*?\n    \}/)[0];
    const rank = playlist => runInNewContext(`${identity}; ${rankFunction}; playlistRank(playlist)`, {
        playlist,
    });
    const entries = [{ id: 'SE' }, { id: 'PLone' }, { id: 'local-playlist:1' }, { id: 'LM' }, { id: 'PLtwo' }];
    entries.sort((a, b) => rank(a) - rank(b));
    assert.deepEqual(entries.map(p => p.id), ['local-playlist:1', 'LM', 'PLone', 'PLtwo', 'SE']);
});

test('deletion protects system lists and requires online sign-in for YouTube', () => {
    const source = read('app/qml/components/PlaylistActions.qml');
    const expression = source.match(/readonly property bool canDelete: ([\s\S]*?)\n    width:/)[1];
    for (const [id, local, signedIn, offline, expected] of [
        ['LM', false, true, false, false], ['SE', false, true, false, false],
        ['PLone', false, true, false, true], ['PLone', false, false, false, false],
        ['PLone', false, true, true, false], ['local-playlist:1', true, false, true, true],
    ]) {
        assert.equal(runInNewContext(expression, {
            playlistId: id, local, playlist: {}, NumaAuth: { isSignedIn: signedIn }, NumaNetwork: { offline },
        }), expected);
    }
    assert.match(source, /onTriggered: root.confirmDelete\(\)/);
    assert.match(source, /onAccepted:/);
    assert.equal(runInNewContext(expression, {
        playlistId: 'PLowned', local: false, playlist: { editable: false },
        NumaAuth: { isSignedIn: true }, NumaNetwork: { offline: false },
    }), true);
});

test('only a local custom cover replaces its full-view gradient', () => {
    const source = read('app/qml/views/playlist/PlaylistView.qml');
    const expression = source.match(/gradientCover: ([\s\S]*?)\n            localGradientCover:/)[1];
    for (const [isLocal, hasCustomCover, expected] of [
        [true, false, true], [true, true, false], [false, false, true],
    ]) {
        const artwork = 'https://example.test/cover.jpg';
        assert.equal(runInNewContext(expression, { artwork, root: {
            isLocal, isLikedPlaylist: false, highResolutionArtwork: url => url,
            detail: { playlistId: 'PLcustom', title: 'Prueba', hasCustomCover, thumbnail: artwork },
        } }), expected);
    }
    const sidebar = read('app/qml/components/home/NavigationSidebar.qml');
    assert.match(sidebar, /PlaylistArtwork \{[^}]*media: shortcut.modelData[^}]*artwork: shortcut.artworkUrl[^}]*customArtwork: shortcut.artworkOverride/);
});

test('home cards instantiate one cover renderer and preserve custom and recommended covers', () => {
    const card = read('app/qml/components/home/MediaCard.qml');
    assert.match(card, /sourceComponent: root.playlistBadge \? playlistArtwork : standardArtwork/);
    const cover = read('app/qml/components/PlaylistArtwork.qml');
    const expression = cover.match(/readonly property bool generated: ([\s\S]*?)\n    readonly property/)[1];
    for (const [kind, media, artwork, customArtwork, expected] of [
        ['local', {}, 'cover', '', true],
        ['local', { hasCustomCover: true }, 'cover', '', false],
        ['local', { hasAutomaticCover: true }, 'cover', '', false],
        ['liked', {}, 'cover', '', true],
        ['liked', {}, 'cover', 'custom', false],
        ['episodes', {}, 'cover', '', true],
        ['playlist', {}, 'cover', '', false],
        ['playlist', {}, '', '', true],
    ]) {
        assert.equal(runInNewContext(expression, { kind, media, artwork, customArtwork, fallbackGenerated: false }), expected);
    }
});

test('sidebar keeps the first visible copy and only falls back to titles for missing IDs', () => {
    const source = read('app/qml/components/home/NavigationSidebar.qml');
    const functions = source.match(/^    function (visiblePlaylists|playlistIdentity|samePlaylist)\(.*?\) \{[\s\S]*?^    \}/gm).join('\n');
    const cloud = [
        { id: 'local-playlist:removed', source: 'local' },
        { id: 'offline-playlist:VLone', title: 'Remote' },
        { id: 'FEmusic_liked_videos' },
        { id: 'more', title: 'Anonymous' },
        { browsePayload: { browseId: 'VLthree' } },
    ];
    const local = { id: 'local-playlist:present', source: 'local' };
    const items = [local, { id: 'one', title: 'Same' }, { id: 'two', title: 'Same' },
        { title: 'Same' }, { title: 'Anonymous' }, { id: 'VLLM' }, {}];
    const result = runInNewContext(functions + '\nconst root = { playlistIdentity, samePlaylist }; visiblePlaylists(items)', {
        items, NumaLocal: { playlists: [] }, NumaSync: { revision: 1, section: () => cloud, visiblePlaylists: rows => rows },
    });
    assert.deepEqual(Array.from(result), [local, items[1], items[2], items[4], items[5], cloud[4]]);
});

test('both libraries sort a copy by duration or artist and preserve tie order', () => {
    const source = read('app/qml/views/library/LibraryTracks.js').replace('.pragma library', '');
    const sorted = runInNewContext(source + '\nsortedTracks');
    const tracks = [{ artist: 'Z', durationSeconds: 3 }, { artists: ['A'], durationSeconds: 10 }, { artist: 'B' }];
    assert.deepEqual(Array.from(sorted(tracks, 'duration', true)), [tracks[1], tracks[0], tracks[2]]);
    assert.deepEqual(Array.from(sorted(tracks, 'artist', false)), [tracks[1], tracks[2], tracks[0]]);
    assert.deepEqual(Array.from(sorted(tracks, 'title', false)), tracks);
    assert.equal(tracks[0].artist, 'Z');
});
