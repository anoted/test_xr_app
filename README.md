# Kinetic Glyph for Meta Ray-Ban Display

This is a Meta Ray-Ban Display **Web App**, not a WebXR or Quest app. It is designed for the glasses' 600 × 600 additive display and uses D-pad input from the Meta Neural Band.

## Camera text cards for Android

The `android/` directory contains the native Android companion needed for camera-driven display content. It uses Meta's Device Access Toolkit to capture an explicit still from the glasses camera, runs OCR locally with ML Kit, then sends the first three recognized text blocks to the Display as high-contrast card UI. The cards remain on the glasses until the next scan; they are not world-anchored, because Meta's current Display API does not provide spatial anchors.

Camera use is explicit: tap **Start glasses reader**, then **Read text now**. The camera image stays on the phone; only recognized text is sent to the glasses.

### Build the Android companion

1. Install Android Studio and use JDK 17.
2. Create `android/local.properties` from `android/local.properties.example`.
3. Set `github_token` to a GitHub personal access token with `read:packages`; Meta distributes DAT through GitHub Packages.
4. Keep the two `mwdat_*` values as `0` while Meta AI Developer Mode is enabled. Use credentials from the Wearables Developer Center for production.
5. Open the `android/` directory in Android Studio, sync, and install the debug build on your paired Android phone.

The first connection and camera request both open Meta AI for approval. Use the companion's **Connect Meta AI** button first, then start the reader.

## Controls

- D-pad: move focus between controls.
- Select: activate the focused control.
- Move mode: D-pad moves the glyph; Select (or Back) leaves move mode.

The app also works in a desktop browser: arrow keys simulate the D-pad and Enter simulates Select.

## Development

```bash
npm run dev
npm run build
```

## Load it on glasses

1. Build and deploy the app to a publicly available HTTPS URL (the Vite development URL is not enough for the Web Apps flow).
2. Enable Developer Mode for your Meta Ray-Ban Display glasses in the Meta AI app.
3. In the Meta AI app, open **Devices → Display Glasses settings → App connections → Web apps**.
4. Choose **Add a web app**, then enter the deployed HTTPS URL.

For visual QA, use Meta's Ray-Ban Display Web App Simulator Chrome extension. It reproduces the display's 600 × 600 viewport and sends D-pad key events.
