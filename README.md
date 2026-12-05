# SID PLAYER

FEEL THE SOUND. OWN THE MOMENT.
Audio and video player: AMOLED black + neon red. Kotlin, Jetpack Compose, Material 3, Media3, Room, DataStore.

## Build the APK with GitHub Actions (no computer needed)

1. Create a new GitHub repository (private is fine).
2. Upload everything in this folder to it (keep the folder structure, including the hidden `.github` folder).
3. Open the repository's **Actions** tab. The workflow "Build SID PLAYER APK" runs on every push. You can also start it by hand with **Run workflow**.
4. When it finishes, open the run and download the artifact **SID-PLAYER** (it contains `SID-PLAYER.apk`).
5. Install the APK on your phone (allow "install unknown apps" when asked).

### বাংলায় সংক্ষেপে
1. GitHub-এ একটি নতুন repository বানান।
2. এই ফোল্ডারের সব ফাইল (লুকানো `.github` ফোল্ডারসহ) upload করুন।
3. **Actions** ট্যাবে "Build SID PLAYER APK" চালু হবে। শেষ হলে artifact **SID-PLAYER** ডাউনলোড করুন।
4. ভেতরের `SID-PLAYER.apk` ফোনে install করুন।

## What is where

| Area | File |
|---|---|
| Colors, fonts, motion switch | `ui/theme/Theme.kt` |
| Press feedback, glow, switch, shimmer, empty state, feedback pill | `ui/components/Interaction.kt` |
| Cards, rows, real spectrum view | `ui/components/Media.kt` |
| Cinematic splash | `ui/screens/Splash.kt` |
| Home dashboard | `ui/screens/Home.kt` |
| Full music player, queue, mini-player | `ui/screens/NowPlaying.kt` |
| Equalizer | `ui/screens/Equalizer.kt` |
| Music, Video, Playlists, Settings | `ui/screens/Library.kt` |
| Video player (gestures, speed, subtitles) | `VideoPlayerActivity.kt` |
| Background playback, MediaSession, notification | `playback/PlaybackService.kt` |
| Equalizer, BassBoost, Visualizer wrapper | `playback/AudioEffectsController.kt` |
| Library scan | `data/MediaScanner.kt` |
| Favorites, history, playlists | `data/Db.kt` (Room) |
| Settings | `data/Settings.kt` (DataStore) |

## Notes

- Fonts are bundled in `app/src/main/res/font`. The display and body fonts are both from the Inter family (SIL Open Font License, see `FONT-LICENSE-Inter.txt`). Bengali text uses the system font automatically.
- The audio visualizer uses Android's `Visualizer` API on the real audio output and needs the "record audio" permission. If it is denied or unsupported the player says so instead of showing fake bars.
- The equalizer and bass boost use Android's `Equalizer` and `BassBoost`; unsupported features are shown as unavailable.
