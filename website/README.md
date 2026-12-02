# sk.vizhi.me — Cloudflare Pages deployment

Static site for SK Player. No backend, no cookies, no JavaScript, no analytics, no external
requests: every asset (CSS, favicon) is served from this folder.

## Files → URLs (Pages strips the extension)
| File | URL |
|---|---|
| `index.html` | `https://sk.vizhi.me/` |
| `privacy.html` | `https://sk.vizhi.me/privacy` |
| `terms.html` | `https://sk.vizhi.me/terms` |
| `support.html` | `https://sk.vizhi.me/support` |
| `404.html` | served automatically for unknown paths |
| `robots.txt`, `sitemap.xml` | SEO |
| `app-ads.txt` | Google AdMob app-ads (comment-only until ads exist) |
| `_headers` | HSTS, CSP, nosniff, frame-deny, referrer policy |

## Deploy (Cloudflare dashboard)
1. **Workers & Pages → Create → Pages → Connect to Git**, repository
   `officialfoneerp-tech/SK_Player`, branch `release/3.5.1-playstore` (or `main` once merged).
2. Framework preset **None**. Build command **empty**. Build output directory **`website`**.
3. Deploy. The project gets `<project>.pages.dev`; verify `/`, `/privacy`, `/terms`, `/support`
   and a bogus path (404 page) before adding the domain.
4. **Custom domains → Set up a domain → `sk.vizhi.me`.**

## DNS (Cloudflare DNS for `vizhi.me`)
| Type | Name | Content | Proxy |
|---|---|---|---|
| CNAME | `sk` | `<project>.pages.dev` | Proxied (orange) |

Using Cloudflare's nameservers for `vizhi.me` makes the CNAME flatten automatically. If DNS is
hosted elsewhere, either move it to Cloudflare or add the record the Pages dashboard shows you
(it will be a CNAME or the two A/AAAA anycast addresses). Universal SSL is issued automatically;
keep **Always Use HTTPS** on and **Automatic HTTPS Rewrites** on.

## After DNS works
- Play Console → Store settings → *Website*: `https://sk.vizhi.me`
- Play Console → Store settings → *Privacy policy*: `https://sk.vizhi.me/privacy`
- Play Console → *Developer contact* → email `sk@vizhi.me`
- AdMob (later) → *app-ads.txt*: add `google.com, pub-…, DIRECT, f08c47fec0942fa0` to
  `website/app-ads.txt`, redeploy, then verify in AdMob. Google fetches
  `https://sk.vizhi.me/app-ads.txt`.

## Local check
```bash
cd website && python3 -m http.server 8080    # http://localhost:8080
```
