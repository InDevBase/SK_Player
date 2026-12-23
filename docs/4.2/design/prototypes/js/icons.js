/* Inline icon sprite — original stroke glyphs for the SK Player 4.2 design lab. */
(function () {
  const P = {
    home: '<path d="M4 10.5 12 4l8 6.5V20a1 1 0 0 1-1 1h-4.5v-6.5h-5V21H5a1 1 0 0 1-1-1Z"/>',
    folder: '<path d="M3.5 7.5a1.5 1.5 0 0 1 1.5-1.5h4.2l2 2.2H19a1.5 1.5 0 0 1 1.5 1.5v8.8A1.5 1.5 0 0 1 19 20H5a1.5 1.5 0 0 1-1.5-1.5Z"/>',
    search: '<circle cx="11" cy="11" r="6.5"/><path d="m16 16 4.2 4.2"/>',
    settings: '<path d="M19.35 10.51 21.62 10.74 21.62 13.26 19.35 13.49 18.25 16.14 19.69 17.91 17.91 19.69 16.14 18.25 13.49 19.35 13.26 21.62 10.74 21.62 10.51 19.35 7.86 18.25 6.09 19.69 4.31 17.91 5.75 16.14 4.65 13.49 2.38 13.26 2.38 10.74 4.65 10.51 5.75 7.86 4.31 6.09 6.09 4.31 7.86 5.75 10.51 4.65 10.74 2.38 13.26 2.38 13.49 4.65 16.14 5.75 17.91 4.31 19.69 6.09 18.25 7.86 Z"/><circle cx="12" cy="12" r="3.1"/>',
    play: '<path d="M7.5 4.8v14.4L19.5 12Z" fill="currentColor" stroke="none"/>',
    pause: '<path d="M8 5v14M16 5v14" stroke-width="2.6"/>',
    more: '<circle cx="12" cy="5.5" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="18.5" r="1.4" fill="currentColor" stroke="none"/>',
    sort: '<path d="M4 7h10M4 12h7M4 17h4"/><path d="m16 9 3-3 3 3M19 6v12"/>',
    grid: '<rect x="4" y="4" width="6.5" height="6.5" rx="1.4"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.4"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.4"/><rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.4"/>',
    globe: '<circle cx="12" cy="12" r="8.2"/><path d="M3.8 12h16.4M12 3.8c2.5 2.4 3.8 5.2 3.8 8.2s-1.3 5.8-3.8 8.2c-2.5-2.4-3.8-5.2-3.8-8.2s1.3-5.8 3.8-8.2Z"/>',
    back: '<path d="M14.5 5 7.5 12l7 7"/>',
    right: '<path d="m9.5 5 7 7-7 7"/>',
    close: '<path d="M6 6l12 12M18 6 6 18"/>',
    check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    refresh: '<path d="M19.5 12a7.5 7.5 0 1 1-2.2-5.3"/><path d="M19.5 4v4.2h-4.2"/>',
    trash: '<path d="M4.5 7h15M9.5 7V4.8h5V7M6.5 7l.9 12.2a1 1 0 0 0 1 .8h7.2a1 1 0 0 0 1-.8L17.5 7"/><path d="M10 11v5M14 11v5"/>',
    edit: '<path d="m14.8 5.2 4 4L9 19H5v-4Z"/><path d="m12.8 7.2 4 4"/>',
    share: '<circle cx="6" cy="12" r="2.2"/><circle cx="17.5" cy="5.5" r="2.2"/><circle cx="17.5" cy="18.5" r="2.2"/><path d="m8 11 7.5-4.5M8 13l7.5 4.5"/>',
    info: '<circle cx="12" cy="12" r="8.2"/><path d="M12 11v5.5M12 7.8v.4"/>',
    hide: '<path d="M4 4l16 16"/><path d="M9.8 5.6A8.6 8.6 0 0 1 12 5.3c4.4 0 7.5 3.2 8.7 6.7a10.6 10.6 0 0 1-2.7 3.9M6.4 7.3A10.2 10.2 0 0 0 3.3 12c1.2 3.5 4.3 6.7 8.7 6.7a8.5 8.5 0 0 0 3.5-.8"/><path d="M10 10a2.8 2.8 0 0 0 4 4"/>',
    link: '<path d="M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1.4 1.4"/><path d="M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1.4-1.4"/>',
    lock: '<rect x="5" y="10" width="14" height="10" rx="2"/><path d="M8.2 10V7.8a3.8 3.8 0 0 1 7.6 0V10"/>',
    prev: '<path d="M6 5.5v13"/><path d="M19 5.5 9.5 12 19 18.5Z" fill="currentColor"/>',
    next: '<path d="M18 5.5v13"/><path d="M5 5.5 14.5 12 5 18.5Z" fill="currentColor"/>',
    rewind: '<path d="M11.5 6 4.8 12l6.7 6Z" fill="currentColor"/><path d="M20 6 13.3 12 20 18Z" fill="currentColor"/>',
    forward: '<path d="M12.5 6 19.2 12l-6.7 6Z" fill="currentColor"/><path d="M4 6 10.7 12 4 18Z" fill="currentColor"/>',
    playlist: '<path d="M4 6.5h11M4 12h8M4 17.5h6"/><path d="m16.5 10.5 4 2.5-4 2.5Z" fill="currentColor"/>',
    subtitles: '<rect x="3.5" y="5" width="17" height="14" rx="2.2"/><path d="M7 11h4M13 11h4M7 14.5h6M15 14.5h2"/>',
    display: '<rect x="3.5" y="4.5" width="17" height="12" rx="2"/><path d="M8 20h8M12 16.5V20"/>',
    audio: '<path d="M5 10v4h3l4 3.5v-11L8 10Z"/><path d="M15.5 9.2a4 4 0 0 1 0 5.6M18 7a7.4 7.4 0 0 1 0 10"/>',
    help: '<circle cx="12" cy="12" r="8.2"/><path d="M9.6 9.4a2.5 2.5 0 0 1 4.9.8c0 1.7-2.5 1.9-2.5 3.6M12 16.8v.3"/>',
    clock: '<circle cx="12" cy="12" r="8.2"/><path d="M12 7.5V12l3 2"/>',
    film: '<rect x="3.5" y="5" width="17" height="14" rx="2"/><path d="M8 5v14M16 5v14M3.5 9.5H8M3.5 14.5H8M16 9.5h4.5M16 14.5h4.5"/>',
    download: '<path d="M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14"/>',
    image: '<rect x="3.5" y="5" width="17" height="14" rx="2.2"/><circle cx="8.6" cy="10" r="1.6"/><path d="m4.5 17 5-4.5 3.6 3 2.6-2.2 4.3 3.8"/>',
    eye: '<path d="M3.3 12c1.2-3.5 4.3-6.7 8.7-6.7s7.5 3.2 8.7 6.7c-1.2 3.5-4.3 6.7-8.7 6.7s-7.5-3.2-8.7-6.7Z"/><circle cx="12" cy="12" r="2.6"/>',
    chev: '<path d="m9 6 6 6-6 6"/>',
    star: '<path d="m12 3.6 2.6 5.3 5.9.9-4.3 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8-4.3-4.1 5.9-.9Z"/>',
    starFilled: '<path d="m12 3.6 2.6 5.3 5.9.9-4.3 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8-4.3-4.1 5.9-.9Z" fill="currentColor" stroke="none"/>',
    list: '<path d="M8 6.5h12M8 12h12M8 17.5h12"/><circle cx="4.2" cy="6.5" r="1.1" fill="currentColor" stroke="none"/><circle cx="4.2" cy="12" r="1.1" fill="currentColor" stroke="none"/><circle cx="4.2" cy="17.5" r="1.1" fill="currentColor" stroke="none"/>',
    zap: '<path d="M13 2.8 4.8 13.4h6L10.2 21l8.8-11.2h-6.2Z"/>',
    database: '<ellipse cx="12" cy="6.2" rx="7" ry="2.8"/><path d="M5 6.2v5.8c0 1.5 3.1 2.8 7 2.8s7-1.3 7-2.8V6.2M5 12v5.8c0 1.5 3.1 2.8 7 2.8s7-1.3 7-2.8V12"/>',
    wifi: '<path d="M4.2 9.5a11.5 11.5 0 0 1 15.6 0M7 12.4a7.4 7.4 0 0 1 10 0M9.8 15.3a3.3 3.3 0 0 1 4.4 0"/><circle cx="12" cy="18.4" r="1.1" fill="currentColor" stroke="none"/>',
    lock: '<rect x="5" y="10" width="14" height="10" rx="2"/><path d="M8.2 10V7.8a3.8 3.8 0 0 1 7.6 0V10"/>',
    shield: '<path d="M12 3.2 19 6v5.2c0 4.2-2.7 7.4-7 9.6-4.3-2.2-7-5.4-7-9.6V6Z"/><path d="m9 12 2.1 2.1L15 10.2"/>',
    paste: '<rect x="5" y="5" width="14" height="15" rx="2"/><path d="M9 5V4h6v1M9 11h6M9 15h4"/>',
    palette: '<path d="M12 3.5a8.5 8.5 0 1 0 0 17c1.4 0 2.2-.8 2.2-1.8 0-1.2-1-1.6-1-2.7 0-.9.7-1.5 1.8-1.5h1.7a3.8 3.8 0 0 0 3.8-3.8c0-4-3.8-7.2-8.5-7.2Z"/><circle cx="8" cy="10" r="0.9" fill="currentColor" stroke="none"/><circle cx="12" cy="7.4" r="0.9" fill="currentColor" stroke="none"/><circle cx="16" cy="9.6" r="0.9" fill="currentColor" stroke="none"/>',
    volume: '<path d="M5 10v4h3l4 3.5v-11L8 10Z"/><path d="M15.5 9.2a4 4 0 0 1 0 5.6M18 7a7.4 7.4 0 0 1 0 10"/>'
  };
  window.SPIconSprite = '<svg xmlns="http://www.w3.org/2000/svg" style="display:none" aria-hidden="true">' +
    Object.entries(P).map(([k, v]) => `<symbol id="i-${k}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${v}</symbol>`).join('') +
    '</svg>';
  window.icon = function (name, cls) {
    return `<svg class="ic ${cls || ''}" aria-hidden="true"><use href="#i-${name}"/></svg>`;
  };
})();
