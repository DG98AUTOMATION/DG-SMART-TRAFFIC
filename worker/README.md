# DG Smart Traffic – VIETMAP API Proxy

This Cloudflare Worker keeps the VIETMAP **Services API key** on the server. Never put that key in the Android APK or GitHub source.

## Supported VIETMAP v4 endpoints

- `GET /autocomplete?text=...&focus=lat,lng&display_type=5`
- `GET /place?refid=...`
- `GET /geocode?... `
- `GET /reverse?lat=...&lng=...&display_type=5`
- `GET /route?point=lat,lng&point=lat,lng&vehicle=car|motorcycle`
- `GET /matrix?... `
- `GET /tsp?... `

Repeated `point` parameters are preserved in order.

## Deploy

1. Install Node.js and Wrangler: `npm install -g wrangler`.
2. Sign in: `wrangler login`.
3. From this folder, add the VIETMAP Services key as a Worker secret:
   `wrangler secret put VIETMAP_API_KEY`
   Paste the **Services / default consumer key** into the hidden prompt. Do not paste it into chat, source files, or GitHub Actions.
4. Deploy: `wrangler deploy`.
5. Copy the Worker URL, for example `https://dg-smart-traffic-vietmap-proxy.<your-subdomain>.workers.dev`.
6. In GitHub repository **Settings → Secrets and variables → Actions**, add/update:
   - `VIETMAP_PROXY_BASE_URL` = Worker URL (no trailing slash)
   - Keep `VIETMAP_TILE_API_KEY` as the Tilemap Consumer key.

After setting the GitHub secret, run **Actions → build-debug-apk → Run workflow** (or push a new commit) to rebuild the APK with the proxy URL.

## Security and quotas

- The Services key is read only from the Worker secret `VIETMAP_API_KEY`.
- Add a Cloudflare WAF/rate-limiting rule for this Worker before public production use. VIETMAP APIs are metered; do not assume every API is enabled on the consumer.
- HTTP status and response body from VIETMAP are passed through so the Android app can display actionable errors.
- Only listed API paths and parameters are forwarded. No arbitrary upstream URL proxying is possible.
