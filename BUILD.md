# Debug build

Run `node tests/extractor.test.cjs`, then `gradle --no-daemon :app:assembleDebug` with JDK 17 and Android SDK 35. The Android verification workflow attaches the debug APK as an artifact. No live user data is needed for the build.
