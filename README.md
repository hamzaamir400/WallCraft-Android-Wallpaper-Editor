# WallCraft — Android Wallpaper Editor

WallCraft turns a photo into a wallpaper you can preview, save, and apply directly from your Android device. It combines a photo editor with a searchable local library, so you can keep a collection of wallpapers and find your favorites again.

Built as a Mobile Application Development CCP project.

## Features

| Area | What you can do |
| --- | --- |
| **Studio** | Import an image from your device or capture a new photo using the camera. |
| **Editor** | Crop, rotate, zoom, and reposition the image. Compare the original and edited previews before saving. |
| **Categories** | Get an on-device category suggestion with ML Kit or choose a category manually. |
| **Library** | Save wallpapers locally, search the collection, filter by category, and mark favorites. |
| **Wallpaper settings** | Apply an image to the home screen, lock screen, or both where supported by the device. |
| **Storage controls** | Review local storage usage, clear non-favorites, or delete saved app data. |

## Technology stack

- **Kotlin, Jetpack Compose, and Material 3** for the Android app and its interface.
- **ViewModel, coroutines, and StateFlow** for screen state and background work.
- **Room** for wallpaper records and **local files** for images.
- **ML Kit on-device image labeling** for category suggestions.
- **Coil** for image loading and **Android WallpaperManager** for applying wallpapers.

## Run locally

1. Open the folder containing `settings.gradle.kts` in Android Studio.
2. Install **Android SDK Platform 36.1** and configure a compatible Gradle JDK. The project targets API 36 and supports devices running **API 24 or later**.
3. This export includes `gradle/wrapper/gradle-wrapper.properties` for **Gradle 9.3.1**. If wrapper scripts or the wrapper JAR are missing, use a local Gradle 9.3.1 installation. From the project root, run `gradle wrapper --gradle-version 9.3.1` to generate them.
4. For a local debug build, if the root `debug.keystore` is absent, remove `signingConfig = signingConfigs.getByName("debugConfig")` from the `debug` block in `app/build.gradle.kts`. This lets the Android build use its default debug signing. The export's release signing is configured separately.
5. Sync Gradle, select the **app** configuration, and click **Run**. Use a physical device to test the wallpaper and camera flows.

The wallpaper workflow uses on-device processing and local storage. The implementation does not reference a Gemini API key. The first Gradle sync needs internet access to fetch dependencies.

Once the wrapper is available, run these commands from Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

## Source layout

| Directory under `app/src/main/java/com/example/` | Responsibility |
| --- | --- |
| `ui/screens/` | Studio, Editor, and Library screens |
| `ui/viewmodel/` | Screen state, editing actions, and library operations |
| `domain/` | Image processing, category suggestions, and wallpaper application |
| `data/local/` | Room database, DAO, and wallpaper records |
| `data/repository/` | Local image and wallpaper data operations |

Unit tests, including Robolectric tests, are under `app/src/test/`.
