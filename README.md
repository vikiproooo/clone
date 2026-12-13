# Clone

A free, open-source frame-by-frame animation and drawing app for Android,
inspired by the workflow of classic flipbook animation apps.

Built natively with **Kotlin**, **C++** and an **OpenGL ES** drawing canvas.
No cross-platform framework, no account, no ads, no tracking.

## Stack

- **Kotlin** - app, UI, state and the OpenGL ES renderer
- **C++ (NDK)** - native pixel operations such as flood fill
- **OpenGL ES 2.0** - the drawing canvas
- **Gradle / Android SDK** - build

## Build

The APK is built by GitHub Actions (see `.github/workflows/ci.yml`).
Every push runs a Gradle build and uploads `clone-apk` as an artifact.

Locally (with an Android SDK and NDK installed):

```sh
gradle :app:assembleDebug
```

## Features (work in progress)

- OpenGL ES drawing canvas
- Brushes, eraser, fill, shapes, text, lasso
- Frame-by-frame animation timeline
- Layers with opacity, blending and visibility
- Onion skinning
- Playback and export

## License

MIT
