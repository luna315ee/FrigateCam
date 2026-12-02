# Frigate Cam Android

Android WebView companion for an existing Frigate NVR. The app opens Frigate's own authenticated interface, providing the features supported by the installed Frigate version and the user's permissions.

## Build APK
GitHub Actions builds a debug APK on pushes to main/master and on manual workflow dispatch. Open Actions, select "Build Frigate Cam APK", and download the FrigateCam-debug-apk artifact from a successful run.

## Connect
Launch the app and enter your Frigate URL, commonly https://HOST:8971 for the authenticated UI. Sign in inside the app. The app stores only the server URL and uses Frigate's own web login session.

## Features and limits
- Frigate live view, camera grid, event history, recordings, object search and supported controls are provided by the embedded Frigate UI.
- The app includes best-effort event polling and local notifications while the app is open.
- Two-way audio is available only when the camera, Frigate/go2rtc WebRTC setup, HTTPS, codecs and network configuration support it.
- This first build does not provide reliable background push notifications. A later release can add a secure push service.
- Use HTTPS and a secure remote-access method. Do not expose Frigate directly to the public internet.


Build workflow configured in `.github/workflows/android.yml`.

APK workflow retry using current SDK package list.
