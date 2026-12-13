# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.0.30]

### Fixed
- **Hush crashed when it was opened after updating to 1.0.29.** Home started loading before one of its settings had been set up. It is now set up first. Everything in 1.0.29 is included.

## [1.0.29]

### Added
- **Clear reasons when a song will not play.** If YouTube is blocking the connection, Hush says so, with a **How to fix** button listing the steps (switch Wi-Fi and mobile data, airplane mode, wait, restart the router). Songs that were removed or are restricted are skipped with a short note, a rejected stream link is quietly retried once with a fresh one, and other problems offer **Copy details**.
- While blocked, Hush tests the connection gently every 5 minutes and clears the warning when it works again. Home shows a small notice too.
- **More animation:** lyrics lines further from the current one are softly blurred (Android 12 and newer), the bottom bar pill grows into the chosen tab and its icon bounces, loading screens show shimmering placeholder rows (credit line kept), animated equalizer bars mark the song that is playing in lists and the queue, song lists and mood tabs arrive one row after another, queue and list rows slide when one is removed, press and hold a Home cover to lift it and open its menu, the Home title shrinks as you scroll, the cover shrinks toward the mini player as you drag the player down, and the seek track gets thicker while you touch it.

### Changed
- **Far fewer requests to YouTube.** Home rows that need YouTube are saved on the phone for 6 hours, requests go out at most 3 at a time, "Made for you" uses 3 starting songs (was 5), "Because you liked" uses 1 (was 2), suggested artists no longer use song-info lookups, artist photos are kept for a week and playlist searches are limited to 3 a day. After a block, Home stops background requests for 15 minutes. The Refresh button asks YouTube again, but only once every 30 seconds.
- **Suggested artists and playlists** now sit lower and move around with the other rows each time Home refreshes. They never take the first two spots. Your playlists, Recently played and the Top 5 stay at the top.

## [1.0.28]

### Changed
- **The slide-up messages are gone.** Add to queue, Play next and Like are now shown on the song itself: the cover pulses and a check or heart pops on it.
- **Player motion.** The player springs up, the cover grows out of the mini player, and dragging the player down now follows your finger and springs back if you let go early.
- **The cover breathes with the music.** It shrinks with a soft shadow when you pause and grows back when you play.
- **Song changes glide.** The cover cross-fades and the title and artist slide in. The play and pause icons turn into each other, the seek thumb grows while you drag it, and the heart pops with a bigger bounce.
- **Home.** Covers arrive one after another, the mini player springs up the first time a song starts, and every cover and button dips and springs back when tapped.

### Added
- **Settings → Animations** (Full, Reduced or Off).

## [1.0.27]

### Fixed
- **Home rows no longer overlap.** In v1.0.26 the covers of a row such as Recently played were drawn on top of its title and on the row above. Every row now has its title above its covers again.

## [1.0.26]

### Changed
- **Home plays songs like the one you tapped.** Tapping a song on Home or on a mood tab (Chill, Focus and so on) now plays that song and then songs related to it, instead of the rest of the row. The Daily Mix Play button, Liked songs and your playlists still play in order.
- **Recently played ignores quick skips.** A song is added to Recently played, and counted in your stats and taste, only after you have listened for 10 seconds.

### Added
- **Three-dot menu on Home songs.** A small dot on every cover, the featured card and the top 5 rows opens Play next, Add to queue, Like, Add to playlist, Go to artist, Share and Don't play this. The mood tab list has Like and Go to artist too.
- **Suggested artists and Suggested playlists on Home**, worked out from the artists you play most. Only artist names are sent to YouTube Music to find them. They are kept for the day.
- **Animations.** Covers press in when tapped, Home rows fade in as they load, the filter chips change colour smoothly, the heart pops when you like a song, and short messages such as "Added to queue" slide up from the bottom.

## [1.0.25]

### Fixed
- **Search no longer fills the queue with search results.** Tapping a song in the search results now plays that song, then songs similar to it, instead of the rest of the search results.
- **The screen stays on while full-screen lyrics are open**, so it no longer goes to sleep while you read along.

## [1.0.24]

### Changed
- **Lyrics look and feel.** The full-screen lyrics now cover the whole screen with no gaps at the top or bottom, and the lyrics no longer run under the navigation buttons.
- Lines now animate as the song moves on: the current line grows and brightens, the one before it shrinks and fades, and the list glides to keep the current line in view. The card under the player is a fixed size, so the page no longer jumps around.
- Removed the "Lyrics from ..." credit text from the lyrics screens. The sources are still named in Settings and in the privacy policy.
- Pressing Back closes the full-screen lyrics first.

## [1.0.23]

### Added
- **Lyrics.** Scroll down in the player to see lyrics that follow the song line by line. Tap **Expand** for a full-screen view, and tap any line to jump to it. If you scroll by hand, a **Sync** button brings you back. Lyrics are off until you turn on **Show lyrics** in Settings. Hush tries LRCLIB first, then NetEase Music, then lyrics.ovh (text only), and remembers what it found, so each song is looked up once. Not every song has lyrics. DJ mode does not show lyrics.
- **Clear saved lyrics** in Settings.
- The queue now marks songs as **Added by you** or **Suggested**.

### Fixed
- Songs you add to the queue now play in the order you added them, before the songs Hush suggests. Before, they were added behind the suggestions, so after a song or two the music moved on to other songs.
- Tapping a new song no longer throws away the songs you queued. They play right after the song you picked.

## [1.0.22]

### Fixed
- The credit line "Developed by Manan Madani" showed twice while the Home screen was loading. It now shows once.
- When adding songs from the DJ deck's search, the three-dot menu now has **Add to DJ queue** next to Play next and Mix in now.

## [1.0.21]

### Changed
- **DJ mode is now fully separate from the rest of the app.** Songs you play outside the DJ tab always start normally, and are never mixed into a DJ set. Queue buttons (Play next, Add to queue) outside the DJ tab belong to the normal player only.
- DJ mode and normal playback no longer play at the same time: starting one pauses the other, and the DJ set is kept so you can resume it. It no longer ends when you play a normal song.
- The mini player at the bottom shows whichever of the two is playing.
- **DJ stats look like the normal stats.** The DJ stats page now matches the listening stats page (listened, sets and plays cards, top songs, top artists, recently played). **Reset DJ stats** is on that page and no longer in Settings.
- **Fresher lists.** Home rows, the mood mixes and the DJ suggestions that are not personal now change every time, and a refresh brings new songs. Refreshing Home also refreshes the open mood mix.

### Added
- **DJ is in backups.** Your DJ history, DJ stats and set mood are saved and restored with the rest of your backup.
- **Credit on every loading screen.** "Developed by Manan Madani" now shows under every loading spinner in the app.


## [1.0.20]

### Added
- **DJ history and stats.** DJ mode now keeps its own history and numbers (sets, songs played, listening time, top songs and artists, recently played), separate from your normal listening. Open it from **History and stats** on the DJ tab. Playing in DJ mode no longer changes your normal history, stats or taste, and what you play in DJ mode shapes DJ suggestions only.
- **A screen for the queue and search.** **Queue and search** on the decks screen opens a page with the search bar, your "Up next" queue (drag to reorder) and suggestions.
- **Clear DJ history and stats** in Settings.

### Changed
- **New tab order.** Home, Search, DJ, Library. DJ takes the old Library spot and Library moves to the end.
- The decks screen keeps the play, skip, stop and Mix now buttons on screen at all times.

### Fixed
- The search and add button on the decks screen did nothing.
- The queue was hard to reach on the decks screen.


## [1.0.19]

### Added
- **No more repeats in DJ mode.** Hush remembers the songs it played in recent sets (on your phone only) and skips them. Searches are more varied, the same artist is spread out, and a Refresh button rebuilds the list.
- **Search and add.** The DJ tab has a search bar. Add any song to the DJ queue, play it next, or mix it in now.
- **A queue you can manage.** "Up next" shows your queued songs. Drag the handle to reorder, tap the cross to remove. It also shows on the decks screen.
- **Tapping a song mixes it in.** While a DJ set is on, any song you tap anywhere in the app mixes into the set instead of starting the normal player. Play and Shuffle buttons mix in the first song and queue the rest.
- **More club feel.** A rising whoosh before each drop and a bass hit as the new song lands, loop rolls, short echo throws at the end of phrases, a vinyl-brake slowdown when you pause or stop, and mixes that start on the beginning of a phrase. Songs at double or half tempo now match, and songs that cannot be matched get a quick cut with an echo instead of a plain fade.
- **Beat-driven decks screen.** The screen glows and the bars move with the beat. Nothing flashes. It also shows the set phase (Warm-up, Build, Peak, Breather, Cool-down) and a "Drop in" countdown.

### Changed
- Bass swap, filter sweeps and echo now run by themselves. The switches and effect pads are gone.
- The effects are stronger, so you can hear them.


## [1.0.18]

### Added
- **DJ mode.** A new fourth tab, **DJ**, with an endless list of club-friendly songs picked from what you listen to most (remixes, techno, house and more). Tap a song or **Start DJ set** and Hush mixes the songs like a DJ: it matches the tempo, brings each new song in on the beat, swaps the bass, sweeps a filter and fades the old song out in an echo. The next songs are downloaded to temporary storage and analysed on your phone ahead of time, on Wi-Fi or mobile data.
- **DJ decks screen.** Two spinning decks, BPM and speed, beat lights, a crossfader that shows the blend, an energy meter, effect pads, and **Mix now**, **Skip**, **Play/Pause** and **Stop** buttons.
- **Set shapes.** Steady, Build up or Waves, so the set has highs and lows.
- **DJ settings.** Switches for Bass swap, Filter sweeps and Echo out in Settings.

### Good to know
- Beat matching works best on steady dance music. Songs without a clear beat get a smooth fade instead.
- DJ mode uses more data and battery than normal playback, because songs are downloaded first.

## [1.0.17]

### Added
- **A clear message when a song won't load.** Instead of staying at 0:00, the player now says "No internet connection" or "Couldn't load this song" with **Retry** and **Skip** buttons.
- **A "Rediscover" row on Home.** Songs you loved but haven't played for two weeks or more, in a different order each time. It is worked out on your phone from your listening.

### Changed
- The time-of-day row ("Your morning picks" and so on) now appears much sooner: it needs 3 songs you have listened through at that time of day, instead of 4 songs played twice.

## [1.0.16]

### Added
- **Backups now hold everything.** Besides liked songs and playlists, a backup includes recently played songs, what Hush learned about your taste (skips, "Don't play this" and listening scores), your listening stats and your settings (theme, accent colour and the switches). Moving to a new phone keeps your recommendations.
- **Backups are locked with a password.** Each backup is encrypted with AES-256 (GCM), and the key comes from your password with PBKDF2-SHA256. Hush can't recover a forgotten password.

### Changed
- Backup files are now saved as `Hush-backup.hush`. Older plain `.json` backups can still be restored.
- Restoring adds the backup's songs and playlists to the library. Taste, stats and settings in the backup replace the ones on the phone, which suits a new phone.

## [1.0.15]

### Fixed
- Songs that stayed stuck at 0:00 and would not play. YouTube changed how it hands out audio links, so Hush's music engine (NewPipe Extractor) is updated from 0.26.5 to 0.27.1.
- Update alerts arrive sooner. Hush now looks for a new version every time you bring the app to the front (at most every 10 minutes), not only when it starts from scratch, and the background check runs about every 3 hours instead of 6.

## [1.0.14]

### Added
- **Recommendations based on what you really listen to.** Hush gives each song and artist a taste score on your phone: playing a song through or replaying it raises it, skipping it early lowers it, and old listening fades over time.
- A **Made for you** row on Home, built from songs related to the ones you play most, with artists you listen to most first.
- A time-of-day row on Home ("Your morning picks", "Your afternoon picks", "Your evening picks" or "Your late-night picks") with the songs you often play at that time of day.

### Changed
- The Daily Mix and the endless queue now use your listening, not only your likes.
- "Forget skip history" in Settings is now "Forget what Hush learned" and clears both skips and listening scores.

## [1.0.13]

### Fixed
- Hush now tells you about a new version on its own. It checks about every six hours in the background, even when the app is closed, and shows a notification when an update is out. Before, it only looked once a day and only while the app was open.
- The in-app update banner now checks every time you open Hush (at most every 30 minutes).

### Changed
- Turn this off any time with "Check for updates automatically" in Settings > Updates.

## [1.0.12]

### Added
- "Don't play this" and "Don't play this artist" in the song menu. Hush stops suggesting and queueing them. Undo it in Settings > Recommendations.
- Hush learns from skips, on your phone only: an artist you keep skipping in the first seconds is left out of suggestions. Your own playlists and searches are never changed. "Forget skip history" in Settings clears it.

### Changed
- Smarter endless queue: when your queue runs out, Hush now looks at your last few songs instead of only the last one, blends the suggestions, and avoids playing the same artist back to back.
- Daily Mix and the "Because you liked" rows also leave out hidden songs and artists you keep skipping.

## [1.0.11]

### Fixed
- Shuffle now starts on a random song. Before, playing a list with Shuffle always began with the first song, and only the rest was shuffled.

### Removed
- Smooth song changes and DJ mode (added in 1.0.10), to keep Hush small and focused. The new Library design stays.

## [1.0.10]

### Added
- Smooth song changes, Apple Music style: the next song starts while the current one is still ending, and the two blend, so there is no gap. It uses a second player for a few seconds. Switch it off, or pick a blend length of 2 to 12 seconds, in Settings > Playback. Skipping a song also fades the new one in softly.
- DJ mode (beta): adds a tempo ride to the blend, so the ending song speeds up a little and the next one settles back to normal. It is new and may sound better on some songs than others. Switch it on in Settings > Playback.

### Changed
- Library redesigned to match Settings: grouped cards, playlists as clean rows with their cover, and tinted icons for Listening stats, Import, Back up and Restore.

## [1.0.9]

### Added
- Haptic feedback across the app (switch it off in Settings).
- Tap Daily Mix to see its songs, with Play and Shuffle. The round button still plays it straight away.

### Changed
- Cleaner Settings: grouped cards, shorter text, a slimmer layout, and nothing hidden behind the mini player.
- Listening stats redesigned: songs and artists in cards, a bar for each top artist, and a clearer Reset stats button that asks before clearing.
- Update check is now on by default (daily, GitHub only). Switch it off in Settings.

## [1.0.8]

### Added
- Daily Mix on Home: a mix for the day built on your phone from your likes and what you played.
- Listening stats (Library > Listening stats): time listened, top songs and top artists, this month or all time. Stored only on your phone.
- Update check: switch it on in Settings, or tap "Check for updates now". Hush asks GitHub for the newest release and shows a banner on Home when there is one.
- Search inside Liked songs and inside any playlist.

## [1.0.7]

### Added
- Artist pages (top songs and albums) and album pages. Tap an artist in the player, or choose "Go to artist" on any song.
- Search now has Songs, Artists, Albums and Playlists tabs.
- Import a public YouTube, YouTube Music or Spotify playlist from a link (Library > Import a playlist).
- "Save to my playlists" on any album or online playlist.
- Light theme, and three more accent colours (Rose, Gold, Teal). Both are in Settings.
- The Hush logo next to the app name on Home and in Settings.

## [1.0.6]

### Added
- "Your playlists" row on Home with Liked songs and every playlist you made, with cover collages.
- Two home-screen widgets: Now playing (4x2, cover, title, previous / play / next) and Mini (2x2).
  Widgets show only what is playing on your phone and use your accent colour.

## [1.0.5]

### Fixed
- Adding songs to a playlist: every song row now has an "add to playlist" button, and the picker
  lists your playlists (or lets you create one) and confirms with a message. Works in Search,
  Library lists, mood lists and the player.

## [1.0.4]

### Fixed
- Text was dark and hard to read on the dark background; it is now light everywhere.
- Cover art was blurry because YouTube sends tiny thumbnails; Hush now asks for the large version.

### Added
- "Developed by Manan Madani" at the bottom of Home and in Settings.

## [1.0.3]

### Added
- New "Dusk" design: floating navigation, glass mini player, accent colour choice, bundled Inter font.
- Home: mood chips, a featured card and a ranked list for your country.
- Search: live suggestions (optional), recent searches and mood tiles.
- Library: cover collages for playlists, backup and restore to a file.
- Player: colours taken from the cover art, swipe down to close, queue with jump and remove, sleep timer, share.
- Settings screen.

### Changed
- Pull-to-refresh is a refresh button, as before.

## [1.0.2]

### Added
- Home now uses the phone's country and language, with a "Trending in your country" row.
- Region rows (for example Bollywood, Punjabi, Tamil and Telugu in India).
- "Because you liked ..." rows built on-device from your liked songs.
- "Recently played" row, stored only on the device, with a "Clear listening history" action in Library.
- Home rows now appear as soon as each one loads, and there is a refresh button on Home.

### Changed
- Database upgraded to version 2. Existing liked songs and playlists are kept.

## [1.0.1]

### Added
- First public release, signed with a permanent key so future updates install over it.
- Home shelves and song search over YouTube Music, with no account or ads.
- Full player with queue, shuffle, repeat, seeking and an endless related-songs queue.
- Background playback with notification and lock-screen controls.
- Liked songs and local playlists stored on the device.
- GitHub Actions CI and tag-based release workflow.
