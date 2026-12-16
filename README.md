# MelodyPet

Your music. Their food. Your companion.

A native offline Android virtual pet and local music player for API 26 and newer.

## Build and install

Open this folder in Android Studio Ladybug or newer. Use JDK 17, Android SDK Platform 35 and Build Tools 34.0.0. Allow the initial Gradle sync to fetch dependencies. The game itself requires no network connection.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows use gradlew.bat. Alternatively select app and press Run with an Android device connected. For distribution, use Android Studio’s Generate Signed Bundle / APK with your own signing key. The supplied APK uses a debug signature.

## Play

1. Adopt an egg. Tap Feed and use the welcome Munchies to hatch it.
2. In Library, scan the device or choose a folder. A device scan uses READ_MEDIA_AUDIO on Android 13+ and READ_EXTERNAL_STORAGE on older versions. A folder grant works independently. After permission, the app scans MediaStore at launch.
3. Tap a track to queue the current search results. Heart tracks or use + to build a playlist. Open More → Playlists to play favorites or edit membership.
4. Tap the mini-player for artwork, playback modes and seeking. Media3 handles lock-screen, headset and notification commands. MP3, FLAC, WAV, AAC, M4A, Ogg and gapless transitions depend on the contained streams, device decoders and encoder metadata.
5. Feed, pet or nap. Fullness and energy slowly decline with elapsed time. No pet disappears or loses XP. Each 50 XP grants a level. Studio unlocks use levels, First Bite and listening time. Collection species share progress and can be switched freely once unlocked.

| Stage | XP | Affection | Total listening |
|---|---:|---:|---:|
| Baby | 10 | 1 | 0 |
| Juvenile | 60 | 10 | 5 min |
| Adult | 200 | 35 | 1 hour |
| Legendary | 500 | 80 | 10 hours |

## LibriVox in version 1.3

Open Library → Audiobooks → LibriVox and enter the beginning of a title, for example Alice. Search returns up to 12 editions with Internet Archive MP3 chapters. Tap Add to shelf and open the saved edition. Play book queues chapters in order. You can also start at any chapter. MelodyPet saves your place and credits actual playback just like a local audiobook.

Download for offline listening saves MP3 files in the app’s private storage. Allow enough space for an entire book and keep the app running until the download finishes. Cancel retains completed chapters. Retry skips those files. Reopen the book after downloading to build a fully offline queue. Downloads alone earn no food. This version has no individual download removal control.

Search sends the title prefix to librivox.org. Streaming or downloading requests chapter files from archive.org and its delivery servers. These services receive normal connection information such as your IP address. No account, pet data, local media or listening log is sent. Local playback and care continue without network access. LibriVox recordings are public domain in the US. Check local copyright rules elsewhere.

## Audiobooks in version 1.2

Open Library → Audiobooks → Add M4B file. Pick a local DRM-free .m4b audiobook, or choose a folder. Scan device also finds .m4b files indexed by Android as audio. On upgrade, reselect previously imported folders once to recognize books. The picker accepts generic files because Android providers can label M4B as binary data. MelodyPet checks the filename and uses Media3 MP4 playback with device-supported codecs such as AAC.

Tap a book to play or resume. Use the 30-second jump buttons or scrubber in Playing. The shelf remembers each book’s position across restarts and clears it on reaching the end. Books play individually and stay out of music queues and albums. Start over resets playback to the beginning. A single file is one continuous timeline without chapter navigation.

Actual playback earns the same minute and half-hour food rewards, including in the background. Open Home → Feed to use them. Resuming and seeking do not credit skipped time. The full-track bonus still requires a qualifying uninterrupted traversal from the beginning.

There is no Audible account integration or monitoring of other players. Protected downloads and playback in the Audible app do not earn rewards.

## Albums in version 1.1

Open Library → Albums, select a record and tap **Play album**. Tap a track to start partway through. Either action replaces the queue with just that album and switches shuffle and repeat off. You can turn them back on in Playing. Search matches album titles, songs and artists without trimming the album queue. Use View album in Playing to jump to the track list.

Albums use title and album artist, falling back to track artist. Compilations need a consistent album artist tag. Tracks without an album title remain in Library. Tracks sort by disc and track, then title, with unnumbered tracks last on each disc.

Upgrading preserves saves, favorites and playlists. Device music rescans on launch with permission. For previously selected folders, choose each folder again once to load disc and track tags. On Android 8–10 folder selection can provide album artist metadata missing from device scans.

## Accounting and privacy

MusicService owns ExoPlayer and a MediaSession. A traversal credits the lesser of monotonic elapsed time and forward media progress while playing. Pauses, buffering and position discontinuities split the samples. No volume check is made. A natural end or automatic transition can complete each traversal once, requiring a known duration and coverage within 5% capped at one second. Seeking disqualifies completion until restarting at zero. Normal playback after a seek still earns minutes.

Every minute awards one rotating ordinary food. Each 30 minutes adds five Munchies. Completed songs grant two plus one if favorited. Every ten distinct completed track URIs awards a rotating special treat. Album Explorer checks all indexed tracks sharing album artist and album title with at least two tracks.

Room stores the song catalog and an atomic JSON snapshot of the game, counters, playlists and history. A mutex serializes changes from the service and Compose UI. The service checkpoints approximately every two seconds and on playback events. Abrupt process death can lose the last uncommitted interval. Committed totals survive restart without replaying past events. The queue and partial traversal are session-only. DataStore holds theme and motion preferences. The optional LibriVox feature uses internet permission. No write-storage or account permissions are used. Uninstalling clears progress.

## MVP scope and checks

- RoomArt draws original pixel sprites using Compose Canvas. Animation uses a timed fallback without audio analysis.
- The catalog merges scans by URI. Indexing the same file through both providers can create two entries. Moved or inaccessible files may remain listed. Folder traversal skips unreadable files.
- History keeps 500 recent plays. Daily totals persist independently. Weeks begin Monday. Rankings are lifetime completions.
- JVM tests cover reward boundaries, repeats, distinct songs, seek protection, duplicate completion, save serialization and evolution.
- Device checklist: try denied permission followed by folder selection, play through a locked screen for two minutes, test Bluetooth pause/resume, seek near the end, repeat a favorite, verify earned food, then relaunch and check the pantry. Test at large system font size and with reduced motion.
