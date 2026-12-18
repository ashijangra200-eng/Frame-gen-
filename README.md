# FrameGen Mobile — Stage 1

Target device: POCO X6 Pro (8GB/256GB), Android 16 / HyperOS 3  
Initial capture target: 720p  
Root: not required

## Implemented
- Native Kotlin dark dashboard.
- User-consented MediaProjection screen capture.
- MediaProjection foreground service.
- Capture sizing capped at 1280×720.
- ImageReader latest-frame acquisition and immediate image release.
- Approximate capture cadence/FPS statistics.
- Placeholder interpolation-engine interface.

## Not implemented yet
- Optical-flow or AI frame interpolation.
- Generated intermediate frames.
- Seamless 120Hz replacement of BGMI's rendered frames.
- Internal BGMI FPS access.
- Guaranteed CPU/GPU utilisation readings.

The displayed FPS is the rate at which this app receives captured images, not BGMI's internal render FPS. Screen capture is not a low-latency in-game frame-injection path.

## Build
1. Install Android Studio, Android SDK Platform 36 and JDK 17.
2. Open this folder as an existing Gradle project.
3. Allow Gradle sync.
4. Build > Build APK(s).
5. Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.

No APK has been built or device-tested yet.
