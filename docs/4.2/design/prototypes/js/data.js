/* SK Player 4.2 design lab — deterministic mock library data (no external assets). */
window.SKData = {
  folders: [
    { id: 'movies', name: 'Movies', count: 3, size: '4.6 GB', art: ['art-1', 'art-3', 'art-4', 'art-2'] },
    { id: 'series', name: 'Series', count: 2, size: '2.1 GB', art: ['art-5', 'art-2', 'art-6', 'art-1'] },
    { id: 'downloads', name: 'Downloads', count: 2, size: '810 MB', art: ['art-4', 'art-6', 'art-1', 'art-5'] },
    { id: 'camera', name: 'Camera', count: 1, size: '180 MB', art: ['art-3', 'art-2', 'art-6', 'art-4'] }
  ],
  hiddenFolder: { id: 'private', name: 'Private', count: 2, size: '96 MB' },
  videos: [
    { id: 'v1', title: 'Monsoon Letters', folder: 'movies', folderName: 'Movies', dur: '42:18', secs: 2538, res: '1080p', size: '1.2 GB', when: 'Today', progress: 0.44, left: '23:36 left', isNew: true, art: 'art-1' },
    { id: 'v2', title: 'Night Market', folder: 'movies', folderName: 'Movies', dur: '18:05', secs: 1085, res: '1080p', size: '648 MB', when: 'Yesterday', progress: 0.62, left: '06:52 left', art: 'art-2' },
    { id: 'v3', title: 'Atlas of Dust', folder: 'movies', folderName: 'Movies', dur: '1:32:10', secs: 5530, res: '4K', size: '2.8 GB', when: '2 days ago', progress: 0, art: 'art-4' },
    { id: 'v4', title: 'Signal Lost · S02E04', folder: 'series', folderName: 'Series', dur: '48:30', secs: 2910, res: '1080p', size: '1.1 GB', when: '3 days ago', progress: 0.46, left: '26:12 left', art: 'art-5' },
    { id: 'v5', title: 'Signal Lost · S02E03', folder: 'series', folderName: 'Series', dur: '47:05', secs: 2825, res: '1080p', size: '1 GB', when: '5 days ago', progress: 1, art: 'art-6' },
    { id: 'v6', title: 'Studio Session 07', folder: 'downloads', folderName: 'Downloads', dur: '12:44', secs: 764, res: '1080p', size: '410 MB', when: 'Today', progress: 0.18, left: '10:26 left', isNew: true, art: 'art-3' },
    { id: 'v7', title: 'Coastline (Drone)', folder: 'camera', folderName: 'Camera', dur: '04:26', secs: 266, res: '4K', size: '180 MB', when: 'Last week', progress: 0, art: 'art-2' },
    { id: 'v8', title: 'Field Notes 12', folder: 'downloads', folderName: 'Downloads', dur: '09:12', secs: 552, res: '720p', size: '220 MB', when: 'Last week', progress: 0, art: 'art-4' }
  ],
  sortOptions: ['Newest first', 'Oldest first', 'Title A–Z', 'Duration', 'File size', 'Recently played'],
  recentSearches: ['monsoon', 'drone', 's02', '1080p'],
  settings: {
    resume: true, autoplay: true, background: true, hud: true, showHidden: false
  },
  concepts: {
    a: {
      name: 'A · Meridian',
      tag: 'Cinematic midnight / daybreak',
      summary: 'Deep navy canvas, cyan signal, warm amber for new and resume accents. A billboard hero carries the current watch; rails and folder tiles stay quiet around it.',
      bullets: [
        'Dark-first palette with a cool “daybreak” light theme.',
        'Large editorial hero + 16:9 continue rail; 4-up folder tiles on tablet.',
        '48 px touch targets, 11 px minimum metadata, AA contrast on all text tokens.',
        'Playback screen untouched — approved chrome and tokens preserved.'
      ],
      palette: ['bg', 'surface', 'text', 'muted', 'accent', 'accent-2', 'danger', 'ok']
    },
    b: {
      name: 'B · Counterpoint',
      tag: 'Warm paper / graphite',
      summary: 'Editorial serif display with ruled dividers, teal and copper accents, and a bento home. Library reads like a catalogue ledger instead of a media grid.',
      bullets: [
        'Light-first warm paper theme with a graphite dark twin.',
        'Serif display (Android built-in serif) paired with compact sans metadata.',
        'Bento home: feature + stats + continue shelf; ruled folder ledger.',
        'Fewer rounded corners, stronger typographic hierarchy, no gradients on controls.'
      ],
      palette: ['bg', 'surface', 'text', 'muted', 'accent', 'accent-2', 'danger', 'ok']
    },
    c: {
      name: 'C · Signal',
      tag: 'Instrument panel',
      summary: 'Graphite and porcelain, electric lime signal colour, monospaced tabular data. Built for people who manage a large local library and care about timecodes and counts.',
      bullets: [
        'High-contrast technical aesthetic; lime (dark) / deep olive (light) signal accent.',
        'Mono metadata, compact 56 px rows, status strip and quick actions.',
        'Tablet rail becomes a compact instrument sidebar; folder + video panes side by side.',
        'Accessibility: lime never carries white text; accents use paired on-colours.'
      ],
      palette: ['bg', 'surface', 'text', 'muted', 'accent', 'accent-2', 'danger', 'ok']
    }
  }
};
