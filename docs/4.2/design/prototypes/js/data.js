/* SK Player 4.2 — locked B2 design lab data (deterministic mock media; no external assets). */
window.SKData = {
  paletteThemes: [
    { id: 'b2', name: 'B2 Blue', desc: 'Approved default', light: '#1768F5', dark: '#43B5FF' },
    { id: 'emerald', name: 'Emerald', desc: 'Calm teal', light: '#0F766E', dark: '#5EEAD4' },
    { id: 'violet', name: 'Violet', desc: 'Indigo accent', light: '#4F46E5', dark: '#A99BFF' },
    { id: 'amber', name: 'Amber', desc: 'Warm gold', light: '#9A5B00', dark: '#FBBF24' }
  ],
  sortOptions: ['Newest first', 'Oldest first', 'Name A–Z', 'Largest first', 'Longest first'],
  folders: [
    { id: 'movies', name: 'Movies', count: 3, size: '4.6 GB', cover: 'assets/thumbs/monsoon-letters.jpg' },
    { id: 'series', name: 'Series', count: 2, size: '2.1 GB', cover: 'assets/thumbs/signal-lost-s02e04.jpg' },
    { id: 'downloads', name: 'Downloads', count: 2, size: '810 MB', cover: 'assets/thumbs/studio-session.jpg' },
    { id: 'camera', name: 'Camera', count: 1, size: '180 MB', cover: 'assets/thumbs/coastline.jpg' }
  ],
  hiddenFolders: [
    { id: 'private', name: 'Private', count: 2, size: '96 MB', cover: 'assets/thumbs/field-notes.jpg' }
  ],
  videos: [
    { id: 'v1', title: 'Monsoon Letters', folder: 'movies', folderName: 'Movies', dur: '42:18', secs: 2538, res: '1080p', subs: 'EN', size: '1.2 GB', when: 'Today', added: 20261222, bytes: 1288490189, progress: 0.44, left: '23:36 left', isNew: true, thumb: 'assets/thumbs/monsoon-letters.jpg' },
    { id: 'v2', title: 'Night Market', folder: 'movies', folderName: 'Movies', dur: '18:05', secs: 1085, res: '1080p', subs: 'EN, HI', size: '648 MB', when: 'Yesterday', added: 20261221, bytes: 679477248, progress: 0.62, left: '06:52 left', thumb: 'assets/thumbs/night-market.jpg' },
    { id: 'v3', title: 'Atlas of Dust', folder: 'movies', folderName: 'Movies', dur: '1:32:10', secs: 5530, res: '4K', subs: 'EN', size: '2.8 GB', when: '2 days ago', added: 20261220, bytes: 3006477107, progress: 0, thumb: 'assets/thumbs/atlas-of-dust.jpg' },
    { id: 'v4', title: 'Signal Lost · S02E04', folder: 'series', folderName: 'Series', dur: '48:30', secs: 2910, res: '1080p', subs: 'EN', size: '1.1 GB', when: '3 days ago', added: 20261219, bytes: 1181116006, progress: 0.46, left: '26:12 left', thumb: 'assets/thumbs/signal-lost-s02e04.jpg' },
    { id: 'v5', title: 'Signal Lost · S02E03', folder: 'series', folderName: 'Series', dur: '47:05', secs: 2825, res: '1080p', subs: 'EN', size: '1 GB', when: '5 days ago', added: 20261217, bytes: 1073741824, progress: 1, thumb: 'assets/thumbs/signal-lost-s02e03.jpg' },
    { id: 'v6', title: 'Studio Session 07', folder: 'downloads', folderName: 'Downloads', dur: '12:44', secs: 764, res: '1080p', subs: 'EN', size: '410 MB', when: 'Today', added: 20261222, bytes: 429916160, progress: 0.18, left: '10:26 left', isNew: true, thumb: 'assets/thumbs/studio-session.jpg' },
    { id: 'v7', title: 'Coastline (Drone)', folder: 'camera', folderName: 'Camera', dur: '04:26', secs: 266, res: '4K', subs: '', size: '180 MB', when: 'Last week', added: 20261215, bytes: 188743680, progress: 0, thumb: 'assets/thumbs/coastline.jpg' },
    { id: 'v8', title: 'Field Notes 12', folder: 'downloads', folderName: 'Downloads', dur: '09:12', secs: 552, res: '720p', subs: 'EN', size: '220 MB', when: 'Last week', added: 20261215, bytes: 230686720, progress: 0, thumb: 'assets/thumbs/field-notes.jpg' }
  ],
  recentStreams: [
    { id: 's1', title: 'Mux HLS Test Stream', url: 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8', host: 'test-streams.mux.dev', kind: 'HLS', lastPlayed: '2h ago', fav: true },
    { id: 's2', title: 'Tears of Steel DASH', url: 'https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.mpd', host: 'demo.unified-streaming.com', kind: 'DASH', lastPlayed: 'Yesterday', fav: false }
  ],
  clipboardSample: 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8',
  settings: {
    palette: 'b2',
    resumePlayback: true,
    autoPlayNext: true,
    backgroundAudio: true,
    streamBoost: false,
    streamBoostProExtended: false,
    streamBoostProDiskCache: false
  }
};
