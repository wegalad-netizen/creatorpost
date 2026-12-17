# CreatorPost

A small Android app for TikTok creators: it finds the videos on your phone,
helps you pick the right time to post, and sends videos to TikTok with a
caption you draft in the app.

## What it does

- Lists every video on the device (all storage volumes), newest first, with
  duration and size, and refreshes live as new videos appear
- Composer with video preview, caption box and hashtag chips
  (#fyp, #foryou, #viral, #trending, #tiktok)
- Sends the video + caption to TikTok through Android's share intent, so
  TikTok's own upload screen opens with the video attached
- **Best time**: recommended peak windows, a "good time right now" indicator,
  a reminder notification for the next good slot, plus a posting streak and
  weekly post count
- **Your own results**: log views per sent video (Library → tap → Log views)
  and the Best time screen ranks your posting windows by average views
- **Import from URL**: paste a link and it is handed to
  [SnapVault](https://github.com/wegalad-netizen) (`com.vidgrab.app`) which
  downloads the video; it then shows up in the list
- Drafts and history of sent videos
- **Auto updater**: checks the latest GitHub release of this repo, downloads
  the new APK and opens Android's installer

## What it does not do

- It does not automate follows/likes/comments or fake engagement.
- It does not bypass TikTok's review: you still confirm the post in TikTok.
  Fully automatic posting requires TikTok's Content Posting API and an
  approved developer app.

## Requirements

- Android 8.0 (API 26) or newer
- TikTok installed (`com.zhiliaoapp.musically` or `com.ss.android.ugc.trill`)
- SnapVault installed for URL imports (optional)

## Install

Download `CreatorPost.apk` from the latest release, open it on the phone and
allow "install unknown apps" when asked.

## Build

No Gradle needed. The script uses aapt2, javac, d8, zipalign and apksigner:

```bash
./build.sh          # produces CreatorPost.apk
```

`SDK=/path/to/sdk ./build.sh` if your android.jar / build-tools live elsewhere.
By default it expects:

- `$SDK/sdk-platform/android-34/android.jar`
- `$SDK/sdk-bt37/android-37.0/lib/d8.jar`

(This repo was built on Termux: platform-34 and build-tools zips extracted
into `/tmp/opencode`.)

## Project layout

```
AndroidManifest.xml
res/                    layouts, strings, launcher icon
src/com/creatorpost/
  MainActivity.java       video list, permissions, URL import via SnapVault
  ComposerActivity.java   caption/hashtags + send to TikTok
  TimingActivity.java     best time to post + personal stats + reminder
  LibraryActivity.java    drafts & history, log views
  Store.java              persistence (SharedPreferences + JSON)
  Updater.java            GitHub release auto-updater
  ApkProvider.java        serves the update APK to the installer
  ReminderReceiver.java   posting-window notification
  VideoItem.java          one video row
build.sh                gradle-free APK build
```
