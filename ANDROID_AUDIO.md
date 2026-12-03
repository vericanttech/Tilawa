# Recitation audio on Android

Tilawa streams recitation from Quran Foundation on both platforms, in the voice the user picks (Settings → Reading → Reciter, or the Aa menu while reading; Mishary Rashid Alafasy by default). On Android the player is `audio/Recitation.kt` (Media3), the reciters and their folders are in `audio/Reciters.kt`, and the controls and picker are in `ui/RecitationUI.kt`. A reciter photo is optional: add `res/drawable/reciter_<id>.jpg` (on iOS, an image set `reciter-<id>`) once you have permission to use it. The sections below describe how it works; other reciters use their own folder in place of `Alafasy/mp3`.

## Build the Android app on Windows

Install Android Studio, Android SDK Platform 35, and JDK 17. Open the repository root in Android Studio and sync Gradle. For a fresh checkout, run these commands in PowerShell.

```powershell
git clone --branch redesign/calm-android --single-branch https://github.com/vericanttech/Tilawa.git
Set-Location Tilawa
.\gradlew.bat :androidApp:assembleDebug
```

For an existing checkout, switch to `redesign/calm-android` and run `git pull --ff-only` before building. If PowerShell cannot find Java, point `JAVA_HOME` to the JDK 17 installation. Android Studio can also run the `androidApp` configuration directly.

The APK is at `androidApp\build\outputs\apk\debug\androidApp-debug.apk`. With one emulator or USB-debugging device connected, run `.\gradlew.bat :androidApp:installDebug` to install it. The debug package is `com.tilawa.app.dev`. [Android command-line build guide](https://developer.android.com/build/building-cmdline)

## Stream an ayah

Build the filename from the one-based surah number and one-based ayah number. Pad each to three ASCII digits. Al-Mulk 67:1 is `067001.mp3` and Al-Baqarah 2:255 is `002255.mp3`. The direct audio URLs work without an API key. [Quran Foundation recording format](https://api-docs.quran.foundation/docs/content_apis_versioned/4.0.0/verses-by-page-number/)

This PowerShell command checks the stream and discards the response body. Expect HTTP 206 or 200 and an audio content type.

```powershell
curl.exe --fail --location --silent --show-error --range 0-1023 --output NUL --write-out "%{http_code} %{content_type}\n" "https://verses.quran.foundation/Alafasy/mp3/067001.mp3"
```

Credit **Mishary Rashid Alafasy · Quran Foundation** in Settings → About. Keep the audio files on Quran Foundation’s host and stream them on demand. The provider’s terms prohibit rehosting. User-requested offline downloads have separate conditions. [Quran Foundation terms for recordings](https://api-docs.quran.foundation/legal/developer-terms/#storage-and-offline-copies)

## Add the Android player

1. In `androidApp/build.gradle.kts`, add `implementation("androidx.media3:media3-exoplayer:1.5.1")` to `dependencies`. This version’s AAR declares compile SDK 35, which matches this branch. Add `<uses-permission android:name="android.permission.INTERNET" />` to the app manifest. [Media3 releases](https://developer.android.com/jetpack/androidx/releases/media3)
2. Use one `ExoPlayer` for the reading surfaces. Build a playlist from the current reading segment or Mushaf page. Give each item a `surah:ayah` ID so the UI can identify the exact verse. Prepare the playlist once at the desired starting index, then let Media3 move between items. This gives it the upcoming ayahs before the current one ends. [Media3 playlists](https://developer.android.com/media/media3/exoplayer/playlists)
3. Listen for `Player.Listener.onMediaItemTransition` to update the highlighted ayah. Clear the highlight at `Player.STATE_ENDED` and when the reader leaves the page. Surface playback errors and give the user a way to retry. Stop playback when the app goes to the background and release the player when its owner is disposed.

```kotlin
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.tilawa.app.data.Mushaf
import java.util.Locale

fun recitationItem(ref: Mushaf.Ref): MediaItem {
    val file = String.format(Locale.ROOT, "%03d%03d.mp3", ref.surah, ref.ayah)
    return MediaItem.Builder()
        .setMediaId("${ref.surah}:${ref.ayah}")
        .setUri("https://verses.quran.foundation/Alafasy/mp3/$file")
        .build()
}

fun playRecitation(player: ExoPlayer, refs: List<Mushaf.Ref>, startIndex: Int) {
    if (startIndex !in refs.indices) return
    player.setMediaItems(refs.map(::recitationItem), startIndex, 0L)
    player.prepare()
    player.play()
}
```

## Match the iOS reader

- In `ui/GateScreens.kt`, add a floating headphones button to `ReadingScreen`. Expand it into a compact bar with play/pause and previous/next. Start at the ayah currently in view and highlight the ayah text as the player advances. Let manual scrolling suspend auto-follow. Tapping the active ayah in the bar can resume following. In `RecallScreen`, make audio available when the full ayah is visible.
- In `ui/JuzScreens.kt`, add **Listen to this page** in `PageReader`. Build the playlist with `Mushaf.refs(page, quran)`, highlight the current verse, and stop at the end of the page. Keep listening independent of the **I read this page** action.
- Test online playback across several ayahs, pause/resume, previous/next, and minimizing the player. Check that highlighting follows playback, that changing pages stops the old queue, and that losing the connection shows a retryable error.

The [iOS recitation commit](https://github.com/vericanttech/Tilawa/commit/e7d248dd2275f72221fda5ced9e34f502c694f74) includes the floating player, highlights, and buffering ahead.
