# q7apps.online

Static app directory. No build step, framework or service worker.

Canonical source: branch `q7apps-site` in `lvsmsmch/ai-chat-app-server`.
The server application and the Lunivo website use that repository's `main` branch.

```sh
git clone --single-branch --branch q7apps-site git@github.com:lvsmsmch/ai-chat-app-server.git q7apps-site
cd q7apps-site
python3 tools/version-assets.py .
python3 -m http.server 8766 --bind 127.0.0.1
```

Edit app cards in `index.html`; add the icon and a recent screenshot in `img/`.
Run `tools/version-assets.py` before deployment: it updates local asset URLs in
HTML and CSS using SHA-256 content hashes. It is also reusable for other static
site roots. Keep HTML revalidation enabled in nginx; avoid service-worker caches.

Deployment uses the existing SSH host and nginx document root `/var/www/q7apps/`.
Back up the live directory first, rsync assets and HTML with `--delay-updates`,
and exclude `.git`, `README.md`, `tools/` and `.DS_Store` from the web root.
Do not overwrite nginx API blocks when changing static-site cache headers.

```sh
git add index.html style.css img tools README.md
git -c user.name=lvsmsmch -c user.email=lvsmsmch@users.noreply.github.com commit -m "Обновлена страница приложений"
git push origin HEAD:q7apps-site
```

## Offline games

The catalogue also contains ten games in development. Their product pages live
on the existing domain, without new DNS records or nginx changes:

| Game | Product page | Privacy | Terms |
| --- | --- | --- | --- |
| Jovibop | `/jovibop/` | `/jovibop/privacy/` | `/jovibop/terms/` |
| Hexaloom | `/hexaloom/` | `/hexaloom/privacy/` | `/hexaloom/terms/` |
| Numibop | `/numibop/` | `/numibop/privacy/` | `/numibop/terms/` |
| Slabloom | `/slabloom/` | `/slabloom/privacy/` | `/slabloom/terms/` |
| Tintibop | `/tintibop/` | `/tintibop/privacy/` | `/tintibop/terms/` |

`tools/game-pages.json` describes each game. `tools/build-game-pages.py`
regenerates its product, privacy and terms HTML plus the website SVG mark.
These are ordinary checked-in static pages; Python is an editing helper,
not a runtime dependency. Regenerate and version assets after changing them:

```sh
python3 tools/build-game-pages.py
python3 tools/version-assets.py .
```

The five marks are website graphics, not replacements for Android launcher icons.
The ten WebP screenshots in `img/games/` were captured on 2 December 2026 from
the renamed macOS Defold development builds at arcade-games commit `3c03dba`.
The desktop title bar was cropped; gameplay content was not composited or
repainted. All published screenshots must use English. The Jovibop gameplay
capture explicitly selects English before holding the gameplay scene; the
language-switching regression scenario otherwise changes it to Russian. Some preview states use sample local scores. These are not Android
hardware screenshots. The original captures remain outside this repository in
`/tmp/arcade-website-captures/` for the current editing session.

The games are marked Coming soon: no public Google Play listing is asserted and
no debug APK is hosted. Add verified store URLs and update the status on release.
The game application IDs deliberately keep their original values, so the legal
pages identify both the new display name and its actual Android package.

The legal documents cover the current offline builds, local saves, optional
support email and website access logs. They do not inherit Lunivo/Fret account,
AI, Firebase or advertising features. Review them whenever game data handling
changes. Operator/contact information follows the existing public Imprint.
The nginx log rotation was checked: daily, 14 rotated files. Update the retention
text if that configuration changes. Neither the Lunivo/Fret sites nor API/server
configuration is part of this deployment.


## Games added on 6 December 2026

| Game | Product page |
| --- | --- |
| Signal Encore | `/signal-encore/` |
| Ten, Please! | `/ten-please/` |
| Irovella | `/irovella/` |
| Red Block Dispatch | `/red-block-dispatch/` |
| Trace Assembly | `/trace-assembly/` |

Each product page has `/privacy/` and `/terms/` routes. The fifteen new WebP screenshots show English home, gameplay and settings screens from native macOS Defold builds on 6 December 2026, after the display-name changes and addition of legal links. Only the macOS title bar was cropped; game content was not repainted. Original captures are in `arcade-games/apk/website-five-2026-12-06/` on the editing machine. They are development previews, not Android hardware captures.

These five policies describe local-only game data, support email and website access logs. Signal Encore and Ten, Please! keep scores but do not resume active rounds after process termination; Irovella, Red Block Dispatch and Trace Assembly save unfinished puzzles and validate them on load. The public Imprint no longer links to the discontinued ODR platform (European Commission: https://consumer-redress.ec.europa.eu/site-relocation_en).

Names use different structures: a musical phrase, a playful request, one abstract brand, a three-word dispatch title and a drafting title. Preliminary exact-name web/Play/App Store searches did not identify obvious game-title matches; this is not formal trademark clearance. The old five display names and package IDs are unchanged. No debug APK or unverified store link is published.
