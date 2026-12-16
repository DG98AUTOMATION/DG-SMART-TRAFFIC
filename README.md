# DG Smart Traffic

Android navigation and driver-assistance application for cars and motorcycles.

## Current features

- VIETMAP map display, place autocomplete and place details.
- Current GPS location marker and live GPS speed.
- Car and motorcycle routing using VIETMAP Route v4, including toll estimates for car routes when VIETMAP returns them.
- Multiple route corridor attempts using VIETMAP via points, route de-duplication and route selection.
- Vietnamese text-to-speech turn instructions when VIETMAP route instructions are returned.
- Automatic route recalculation after repeated GPS off-route detection.
- Foreground GPS tracking service keeps navigation updates active while the app is in the background, with a persistent stop action.
- Optional live VIETMAP traffic/congestion overlay, with a permission check and a clear HTTP 423 message.
- User-configured speed threshold with voice overspeed alerts. This is a manually configured threshold, not an automatically detected road speed limit.
- Local incident reports for accidents, congestion, flooding, obstacles and road works, with map markers, two-hour expiry and Android share-sheet export.
- Immersive full-screen Android map view and local search history.

## Phase 1 – VIETMAP integration

- Native Android application using Kotlin.
- Official VIETMAP Android Maps SDK (2.1.0).
- VIETMAP vector street map style for Vietnam.
- Foreground GPS permission and live GPS speed display.
- Basic driving dashboard.
- GitHub Actions workflow to build and upload a debug APK.

## VIETMAP setup

Create a free account at https://maps.vietmap.vn/console-v2/register and verify your email. New accounts currently receive 60,000 trial transactions without a credit card.

The registration email provides two different keys:

- **Tilemap key**: used in this Android app to render the base map. Add it as a GitHub Actions repository secret named `VIETMAP_TILE_API_KEY`.
- **Services key**: used for address search, geocoding and routing APIs. This app calls VIETMAP directly from Android as requested, so the Services key is included in the APK. This is a deliberate security trade-off because APK keys can be extracted. Restrict enabled APIs and quotas in VIETMAP Console, monitor usage, and rotate the key if it is exposed.

To add the tile key:
1. Open repository Settings.
2. Select Secrets and variables → Actions.
3. Select New repository secret.
4. Name: `VIETMAP_TILE_API_KEY`.
5. Value: paste the VIETMAP Tilemap key from the registration email.

Repeat the same process for a second secret named `VIETMAP_SERVICE_API_KEY`, using the Services key. The build workflow injects both keys. The Services key is included in the APK because this project intentionally uses direct Android-to-VIETMAP calls; restrict its API permissions and monitor its quota.

The key is injected into the debug APK at build time. Tilemap keys are client-side keys and should be restricted/monitored in the VIETMAP console where supported. Never commit a Services key to source control.

## Build

The workflow runs on every push to `main` and can also be started manually from Actions. Download artifact `DG-Smart-Traffic-vietmap-debug` after a successful run.

## Current limitations

Automatic speed-limit and camera recognition is not yet enabled. The speed warning currently uses a user-entered threshold. VIETMAP live traffic requires the Traffic service to be enabled for the Tilemap key in VIETMAP Console. Automatic cross-device community synchronization remains future work; current incident reports are stored locally and can be shared manually. GPS speed can be unavailable or inaccurate when GPS reception is poor.
