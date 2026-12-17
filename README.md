# CreatorPost

A small Android app that does one job: get a video from your phone into
TikTok with a caption you draft first.

## What it does

- Lists every video on the device (all storage volumes) with thumbnails,
  duration and size; list or grid view, search, sorting, starred favorites
  and a live count/storage summary that refreshes as videos appear
- Composer with video preview, title + caption + hashtag fields (character
  counter), caption memory, a 🎲 variant button and quick hashtag chips
- **Auto caption**: with a Gemini key it watches the video and writes the
  caption + hashtags; without one it falls back to an offline caption built
  from the video's metadata
- Uploads through Android's share intent, so TikTok's own upload screen opens
  with the video and caption attached
- **Stats**: look up any TikTok account (yours or a competitor's) through the
  EulerStream API to see followers, likes, video count and recent video
  performance - and the change since your last lookup. The API key is pasted
  in the app and stored only on the phone.
- **Import from URL**: paste a link and it is handed to SnapVault
  (`com.vidgrab.app`) which downloads the video; it then shows up in the list
- **Library**: saved drafts and a history of sent videos with view logging
- **Best time**: peak posting windows, "good time right now" indicator, a
  reminder for the next good slot, your posting streak and which hours got
  the most views
- Auto-updates itself from the latest GitHub release of this repo
  (Settings → Check for updates, or automatically on launch)

## What it does not do

- No automated follows/likes/comments or fake engagement.
- No automatic posting: you confirm the post inside TikTok. Fully automatic
  posting requires TikTok's Content Posting API and an approved developer app.
- Auto captions are generated from the file name, not by watching the video.

## Requirements

- Android 8.0 (API 26) or newer
- TikTok installed (`com.zhiliaoapp.musically` or `com.ss.android.ugc.trill`)

## Install

Download `CreatorPost.apk` from the latest release, open it on the phone and
allow "install unknown apps" when asked.

## Build

No Gradle needed. The script uses aapt2, kotlinc, javac, d8, zipalign and
apksigner:

```bash
./build.sh          # produces CreatorPost.apk
```

`SDK=/path/to/sdk ./build.sh` if the toolchain lives elsewhere. By default it
expects:

- `$SDK/sdk-platform/android-34/android.jar`
- `$SDK/sdk-bt37/android-37.0/lib/d8.jar`
- `$SDK/kotlinc/bin/kotlinc` (+ `$SDK/kotlinc/lib/kotlin-stdlib.jar`)

(This repo was built on Termux with the Android platform + build-tools zips
and the Kotlin compiler extracted into `/tmp/opencode`.)

## Project layout

```
AndroidManifest.xml
res/                     layouts (dark theme), strings, colors, drawables
src/com/creatorpost/
  MainActivity.kt        video list, permissions, live refresh
  ComposerActivity.kt    caption/hashtags + send to TikTok
  StatsActivity.kt       TikTok account lookup (EulerStream API)
  CaptionGenerator.kt    offline caption & hashtag suggestions
  ThumbLoader.kt         async video thumbnails
  VideoItem.kt           one video row
  Updater.kt             GitHub release auto-updater
  ApkProvider.kt         serves the update APK to the installer
build.sh                 gradle-free APK build
```
