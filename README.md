# Verso

An offline music player for Android with synced lyrics and a glass-inspired design.

## Features

### Playback
- Plays music stored on your device, including in the background
- Shuffle, repeat one, and repeat all
- Reorderable queue with "Play next" and "Add to queue"
- Sleep timer: 15, 30, 45, or 60 minutes, or end of the current song

### Synced Lyrics
- Loads `.lrc` files, with word-by-word highlighting when available
- Adjustable lyric timing offset
- Full-screen landscape mode with black, white, gradient, or blurred cover backgrounds

### Floating Lyrics
- Draggable pop-up that stays on top of other apps
- Shows previous, current, and next lines
- Seek bar and playback controls

### Home Screen Widget
- Resizable layouts that adapt to the space available
- Cover art, track info, and playback controls
- Glass style tinted to match the album art

### Library
- Favorites and playlists
- Browse by album and artist
- Hide songs you don't want to see

### Sharing
- Share the audio file
- Create song cards and lyric cards with custom backgrounds

## Tech Stack
Kotlin, Jetpack Compose, and Media3 (ExoPlayer).

## Permissions
- **Music and audio:** to read songs on your device
- **Display over other apps:** for floating lyrics
