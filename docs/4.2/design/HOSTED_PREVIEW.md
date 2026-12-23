# Hosted design-lab preview (owner mobile review)

**Preview URL:** https://sk-preview.140-245-240-222.sslip.io/

Status: live, HTTPS (Let's Encrypt), static files only, re-verified 2026-12-23 after the Resume Playback / Auto Play Next / Rename / Hide folder / Delete prototype updates. Root lands on **locked B2 final owner corrections** (B2 Blue, dark, Home folders-only, three tabs: Home / Network / Settings).
This hosts the existing three-concept prototype from `prototypes/` for owner review. No Android app code, release branch, or Play configuration was changed.

## What is hosted

- Dedicated hostname `sk-preview.140-245-240-222.sslip.io` (sslip.io resolves to this VPS public IP `140.245.240.222`; wildcard DNS, no external CDN or paid service).
- Static site root `/var/www/sk-design-preview`, owned `root:root`, mode 755/644, containing only:
  - `index.html`
  - `css/tokens.css`, `css/app.css`, `css/b2.css`
  - `js/icons.js`, `js/data.js`, `js/screens.js`, `js/screens-more.js`, `js/app.js`
  - `assets/thumbs/*.jpg` — 8 local 640×360 mock video stills (~320 KB total)
- No repository, documentation, previews, build artifacts, config, environment files, or credentials are copied into the web root.
- No reverse proxy to any VPS service; Caddy only serves those static files on this hostname. Other Caddy sites (VIZHI, remote desktop, etc.) keep their existing blocks unchanged.
- HTTP on port 80 is the pre-existing nginx default welcome page and does **not** serve the prototype; the URL is HTTPS only.

## Caddy site block appended to `/etc/caddy/Caddyfile`

Backup before change: `/etc/caddy/Caddyfile.pre-sk-preview-<UTC timestamp>` (glob: `/etc/caddy/Caddyfile.pre-sk-preview-*`).

```caddyfile
# SK Player 4.2 design-lab preview (owner review). Static files only; no reverse proxy.
sk-preview.140-245-240-222.sslip.io {
    tls {
        issuer acme {
            dir https://acme-v02.api.letsencrypt.org/directory
            disable_http_challenge
        }
    }
    root * /var/www/sk-design-preview
    header {
        Strict-Transport-Security "max-age=31536000"
        X-Content-Type-Options "nosniff"
        X-Frame-Options "DENY"
        Referrer-Policy "no-referrer"
        Permissions-Policy "camera=(), microphone=(), geolocation=(), payment=(), usb=()"
        Content-Security-Policy "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
        X-Robots-Tag "noindex, nofollow, noarchive"
        Cache-Control "no-cache"
        -Server
    }
    file_server {
        hide .*
    }
}
```

TLS uses TLS-ALPN-01 because nginx owns port 80; certificate issued by Let's Encrypt (valid to 2027-03-22). Caddy was validated with `caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile` and restarted.

## Security isolation & non-exposure checks

- CSP is `default-src 'none'` with only self-hosted script/style and `connect-src 'none'`; the prototype makes **0 external network requests** (also asserted by the interaction test suite).
- Secret-pattern scan of `/var/www/sk-design-preview` and repo prototype found **0 matches**.
- Probe results: `/.env`, `/.git/config`, `/Caddyfile`, `/README.md`, `/docs/`, `/tools/`, `/previews/`, `/server-status`, path-traversal variants → **HTTP 404**.
- `Server` header removed; `X-Frame-Options: DENY`, HSTS, `Referrer-Policy: no-referrer`, `X-Robots-Tag: noindex, nofollow, noarchive`.
- Existing Caddy co-tenants remained on their original blocks (staging responds 302, functional VIZHI 403 as before; remote.noVNC backend returned 502 both before/after — its backend service is separate and untouched). Caddy and nginx services are active.
- Full captured evidence: `evidence/hosting-verification.txt`.

## Verification evidence

- **Interaction suite:** `evidence/preview-verification.json` + `.log` — **128/128 passed** against the live HTTPS URL using Chromium via CDP and Node built-ins (`tools/verify_preview.mjs`). Covers 3-tab shell, folders-only Home, removed Continue/Recent/mini-player, View toggle, Search, separate global Sort, folder/video context menus, three-dot + long-press parity, explicit Hide + Undo, restored Rename / Hide folder / Delete with confirmation, restored Resume Playback + Auto Play Next toggles, Settings subpages, Appearance palettes, background audio, clear history, preserved local + network playback, Network URL/paste/play, recents/favourites, StreamBoost free/premium states, Pro sheet copy rules, components board, mobile 360×640 and 320×568 layout/interaction, tablet scale-to-fit, no JS errors, no external requests.
- **Layout overflow audit:** `evidence/responsive-audit.log` — **384/384 states pass, 0 issues** (`tools/audit_layout.mjs`): 256 baseline (4 palettes × 2 themes × 2 devices × 16 screens), 8 premium entitlement states, 36 small-screen 320×568 states, 84 host-page states across 7 viewports (320–1440 px) × 6 screens × 2 devices.
- **Hosting evidence:** `evidence/hosting-verification.txt` — headers, TLS cert, asset checks, 404 isolation probes, deployed file listing, secret scan, service states, Caddy block. Re-deployed 2026-12-23: `diff -qr prototypes /var/www/sk-design-preview` exit 0, HTTPS 200 with CSP/HSTS/X-Frame-Options intact, regenerate script produced 25 previews (`evidence/preview-generation-2026-12-23.log`).

## Mobile usage notes

- On a phone, the lab bar collapses to compact horizontally scrollable control rows; the active prototype fills the rest of the viewport (no double scrollbars, no horizontal page overflow at 320/360 px).
- Phone mode shows the app layout full-screen. Tablet mode on a phone is scaled to fit width with a notice; open on desktop/tablet for 1:1 tablet layout (tablet frames also scale to fit desktop windows narrower than ~1200 px).
- Deep links use `screen`, `palette`, `theme`, `device`, `entitlement`, `view` and `sheet` parameters, e.g. `https://sk-preview.140-245-240-222.sslip.io/?screen=network&entitlement=premium&theme=light` or `?screen=appearance&palette=emerald&theme=light`.

## Updating / reverting

To update after a future prototype edit (only if owner asks for changes):

```bash
SRC=/home/ubuntu/SK-4.2/docs/4.2/design/prototypes
sudo cp "$SRC/index.html" /var/www/sk-design-preview/
sudo cp -r "$SRC/css" "$SRC/js" "$SRC/assets" /var/www/sk-design-preview/
sudo chown -R root:root /var/www/sk-design-preview
sudo find /var/www/sk-design-preview -type d -exec chmod 755 {} \;
sudo find /var/www/sk-design-preview -type f -exec chmod 644 {} \;
```

To remove the preview after review: restore the pre-change Caddyfile backup (`sudo cp -a /etc/caddy/Caddyfile.pre-sk-preview-... /etc/caddy/Caddyfile`), `sudo caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile`, `sudo systemctl restart caddy`, and optionally `sudo rm -rf /var/www/sk-design-preview`.

No credentials, paid services or Android app code were involved. Awaiting owner design approval.
