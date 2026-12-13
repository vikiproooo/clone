# Clone

A free, open-source frame-by-frame animation and drawing app for Android,
inspired by the workflow of classic flipbook animation apps.

Built with Flutter. No account, no ads, no tracking.

## Features (work in progress)

- Frame-by-frame animation timeline
- Layers with opacity, blending and visibility controls
- Onion skinning
- Brushes, eraser, fill, shapes, text, lasso and more
- Playback and export

## Build

The APK is built by GitHub Actions (see `.github/workflows/ci.yml`).
Every push to `main` runs `flutter analyze`, `flutter test` and
`flutter build apk --release`, then uploads the APK as an artifact.

## License

MIT
