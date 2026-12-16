# DG Smart Traffic – QA Test Plan

## Build under test
- Application ID: `com.dgautomation.smarttraffic`
- Android minimum: API 24
- Target SDK: 35
- Current release candidate: 0.18.0 (versionCode 18)
- Build artifact: `DG-Smart-Traffic-vietmap-debug`

## Automated build gate
- [ ] GitHub Actions `build-debug-apk` completes successfully.
- [ ] `app-debug.apk` is uploaded as the workflow artifact.
- [ ] APK installs and upgrades the existing DG Smart Traffic app without changing its application ID.
- [ ] App launches without a crash.

## VIETMAP map and search
- [ ] Tilemap key renders the base map.
- [ ] Pan, pinch zoom, recenter and current-location marker work.
- [ ] Autocomplete returns results for Vietnamese place names and addresses.
- [ ] Place detail lookup resolves the selected result to valid latitude/longitude.
- [ ] Search history survives app restart.
- [ ] Missing/invalid Services key and HTTP 401/423/429 are shown as actionable errors.

## Routing and alternatives
- [ ] Motorcycle and car profiles are sent correctly.
- [ ] Route search uses current GPS origin, destination, current departure time and VIETMAP Route v4.
- [ ] The app tries the direct route plus four offset corridor waypoints.
- [ ] Invalid/failed corridor responses do not block the other results.
- [ ] Geometries are decoded as GeoJSON [longitude, latitude].
- [ ] Geometrically duplicate routes are removed.
- [ ] Alternatives are limited to routes within the fastest time plus max(2 minutes, 10%).
- [ ] Car routes display VIETMAP toll cost and toll-station count when returned.
- [ ] The selected route is highlighted and fits the map viewport.
- [ ] No route is fabricated if VIETMAP returns no valid alternative.

## Navigation and GPS
- [ ] Start navigation announces the destination in Vietnamese when system TTS supports Vietnamese.
- [ ] Maneuver instructions are announced near the relevant route points.
- [ ] Off-route detection requires repeated GPS deviations before recalculation.
- [ ] Navigation starts a foreground location service and shows a persistent notification.
- [ ] GPS and progress continue with the screen off / app in background.
- [ ] Notification stop action ends the background service.
- [ ] Stopping navigation restores normal foreground GPS updates.
- [ ] Android 13+ notification permission denial does not crash the app.

## Speed alerts
- [ ] User can set and clear a manual speed threshold.
- [ ] Threshold survives app restart.
- [ ] Overspeed warning triggers only above threshold + 5 km/h.
- [ ] Voice alert is rate-limited to avoid repeated announcements.
- [ ] The UI clearly identifies this as a user-configured threshold, not an automatically detected road speed limit.

## Traffic overlay
- [ ] Traffic toggle checks the VIETMAP traffic style endpoint before installing the overlay.
- [ ] Traffic layers are merged into the current base style rather than replacing it.
- [ ] HTTP 423 explains that Traffic access may need to be enabled in VIETMAP Console.
- [ ] Turning the overlay off removes its layers and vector source.
- [ ] Overlay is tested at zoom 10 and above.

## Local incident reports
- [ ] A report can be created at the current GPS location for accident, congestion, flooding, road obstacle or road works.
- [ ] Reports are shown as map markers and expire after two hours.
- [ ] The Android share sheet can send the report and map coordinates.
- [ ] The UI clearly states that reports are local/manual sharing and are not automatically synchronized to other users.

## Lifecycle and regression
- [ ] Rotate/recreate activity and return from background.
- [ ] Deny location permission and grant it later from Android Settings.
- [ ] Test weak GPS, no GPS, mobile data loss and Wi-Fi handover.
- [ ] Verify no duplicate GPS subscriptions during active navigation.
- [ ] Verify no crash when map style or VIETMAP services are unavailable.
- [ ] Check battery use during a 30-minute navigation session.
- [ ] Test at least one Android 10/11 device, one Android 13 device and one Android 14/15 device.

## External dependencies / limitations
- Traffic overlay requires the Traffic capability to be enabled for the Tilemap key in VIETMAP Console; Trial accounts may have it disabled by default.
- Camera and road-specific speed-limit alerts are not marked complete until VIETMAP exposes/activates the relevant Driving Alert data for this consumer and the app can verify the response.
- Cross-device community reporting requires a shared data service; local-only reports must not be described as live community reports.
- Device-based manual testing is still required; a successful GitHub build does not prove GPS, speech, map tiles or VIETMAP account permissions work on a physical phone.
