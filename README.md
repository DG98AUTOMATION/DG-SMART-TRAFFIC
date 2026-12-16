# DG Smart Traffic

Android navigation and driver-assistance application for cars and motorcycles.

## Phase 1 baseline

- Native Android application using Kotlin.
- Google Maps SDK integration point.
- Foreground GPS permission and live GPS speed display.
- Basic driving dashboard.
- GitHub Actions workflow to build and upload a debug APK.

## Build

The GitHub Actions workflow runs on every push to `main` and can also be started manually:

1. Open **Actions** in this repository.
2. Select **build-debug-apk**.
3. Select **Run workflow**.
4. Download the `DG-Smart-Traffic-debug` artifact when the run succeeds.

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## Google Maps API key

The source does not contain a secret API key. To render Google Maps, add a repository Actions secret:

- Name: `GOOGLE_MAPS_API_KEY`
- Value: an Android-restricted Google Maps Platform API key with Maps SDK for Android enabled.

Without this secret, the Android project can still compile, but the Google map tiles will not load. Google Maps Platform may require a billing account; this project prioritizes free usage and does not silently switch on paid services.

## Current limitations

Phase 1 is a foundation, not a complete navigation product. Route guidance, road-specific speed limits, traffic-light and camera datasets, voice alerts, background navigation, and community reports are planned for later phases. The speed shown is the device's GPS speed and can be unavailable or inaccurate when GPS reception is poor.

## Package

`com.dgautomation.smarttraffic`
