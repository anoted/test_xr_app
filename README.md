# Kinetic Glyph for Meta Ray-Ban Display

This is a Meta Ray-Ban Display **Web App**, not a WebXR or Quest app. It is designed for the glasses' 600 × 600 additive display and uses D-pad input from the Meta Neural Band.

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
