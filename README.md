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
