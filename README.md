# FrameGen Mobile — Stage 1 (capture prototype)

Target device: POCO X6 Pro (8GB/256GB), Android 16 / HyperOS 3  
Root: not required. Package: `com.framegen.mobile`.

## Current capabilities
- Native dark dashboard.
- User-consented Android MediaProjection capture.
- MediaProjection foreground service.
- Screen capture capped at 1280×720.
- Latest-frame acquisition and immediate image release.
- Approximate screen-capture FPS and frame interval display.

## Not implemented
- Optical-flow or AI frame interpolation.
- Generated intermediate frames.
- Replacing BGMI's rendered frames or presenting a guaranteed 120 FPS game stream.
- Reading BGMI's internal FPS, CPU/GPU utilisation, or device temperature.
- Automatic game detection, game launching, or performance tuning.

**Important:** The displayed FPS is the rate at which Android delivers captured images to this app. It is not BGMI's internal render FPS. MediaProjection captures the displayed screen and is not a low-latency game-frame injection interface. Actual in-game 60→120 FPS interpolation cannot be promised by an ordinary unrooted Android app.

## Build
A GitHub Actions workflow builds a debug APK on every push to `main` and uploads it as the artifact `FrameGen-Mobile-debug`.
Open the repository's **Actions** tab, select the latest successful **Android APK** run, then download the artifact.

Local build requirements: Android SDK Platform 36, JDK 17, Gradle 8.13.
