# Chirp

![version](https://img.shields.io/badge/version-0.9-blueviolet) ![minSdk](https://img.shields.io/badge/Android-2.2%2B%20(API%208)-green) ![backend](https://img.shields.io/badge/backend-Supabase-3ECF8E)

**A Twitter-style social app built for very old Android phones.**
Modern social features — accounts, posts, likes, replies, photos,
profiles, follows and private chats — running on devices from the
Android 2.2 era. Version 0.9 keeps the simple 0.8.1-style 4-tab layout
and fixes the small-screen and drawing issues seen on a real Vodafone Smart 2.
Each release keeps the version name 0.9; the build number (build-N) is the update.

> Created by **@mrmaqex_founder** (verified owner account — look for
> the blue checkmark in the app).
>
> Tested on real hardware: **Vodafone Smart 2 / Samsung Galaxy Prevail
> (Android 2.3, 320x480)**. Works from Android 2.2 to Android 4 and newer.

## Screenshots

<p align="center">
  <img src="screenshots/profile.jpg" width="300" alt="Chirp profile on a Vodafone Smart 2 (Android 2.3) — @mrmaqex_founder with verified badge">
</p>

<p align="center"><i>Running on real hardware: Vodafone Smart 2, Android 2.3.</i></p>

## Latest fixes (version 0.9)

- **Voice notes** — better AMR playback: tries three player methods and falls back to the phone's music player; recording is 8 kHz mono AMR
- **Chat flicker fixed** — chats are cached, so opening a chat or deleting a message no longer shows an empty screen for a few seconds
- **Communities and Lists removed** — removed from Home, profiles and the app
- **Requests only for private accounts** — the Requests button on Home shows only when your account is set to private
- **Default theme is purple** — theme name: Purple
- **Compose Post button fixed** — buttons no longer share background objects, which drew the Post button blank and in the wrong place on Android 2.3
- **Bottom bar gap fixed** — no empty space under the tabs on Android 2.3 phones
- **Home shortcuts** — two fixed rows; Notifications, Messages and Saved on row one, Requests, Lists, Communities and Admin on row two; nothing cut off
- **Post row header** — author name and verified badge on one line; time moved to the stats line, so "17 hours ago" no longer wraps into three lines

## What's new in v1.1

- **Simple 4-tab layout** — Home, Search, Me, Settings pinned to the bottom edge. Settings tab is back.
- **Notifications and Messages** — buttons at the top of Home with unread counts. "Alerts" is now "Notifications" everywhere.
- **Post actions** — swipe right on a post (or long-press) opens a clean list: Reply, Repost, Like, Save, Copy text, Open post. The cramped action-button row is gone.
- **Small-screen fixes** — fixed cut-off and crowded buttons on Home, Post, Compose, Profile, Edit profile, Chats, Notifications, Messages, Search and Settings (for 320x480 Android 2.3 phones).
- **Chats** — bubbles, online / last seen, sent (✓) and read (✓✓) ticks, photos in chat, voice notes, input pinned at bottom.
- **Profile fixes** — saving works (empty birthday, birthday text like "12 May", pronouns 60, links 400), character counters on every edit field, clear error messages, "Follows you" label.
- **Community creation fixed** — creator is sent and the database has a default.
- **Look** — dark-first palette, 9 themes (Dark, Slate, Plum, Forest, Light, Black, Sunset, Ocean, Rose), app accent color.
- **Refresh buttons + "Loading..." text** on feeds, notifications and messages.
- **Speed** — cached images and shapes, hardware acceleration on newer phones.
- **Owner/admin only tools** — hidden from normal users and shown only to admin accounts: open reports, delete reported posts, ban users.

## Features from earlier versions, still here

- **Messages (private chats)** — conversation list with unread counts, Message button on profiles, delete your own messages
- **Notifications** — likes, replies, follows, follow requests, mentions, reposts and quotes, private to each account
- **Reposts, Bookmarks, Saved** — Repost / Undo repost, repost counts, save posts for later
- **Polls** — 2 to 4 options, vote, see results
- **Voice notes (audio)** — up to 30 seconds in posts and chats
- **Reports** — report a post or a user with a reason
- **Search posts + hashtags** — People / Posts / Tags tabs, trending hashtags, tappable `#tags`
- **Profile extras** — cover photo, pronouns, links, birthday, "Active" (last seen), "Followed by ..." (mutual followers), media gallery, private accounts with follow requests
- **Accounts** — sign up / log in, show/hide password, change password
- **Timeline** — Everyone / Following / Photos & videos / Most liked, view counts
- **Posts** — up to 1000 characters, like, replies, delete with 5-second undo, edit (15 min), photos (up to 5 MB), videos (up to 4 MB, 20s)
- **Drafts, photo viewer with zoom + save, low-data mode, pinned post**
- **Built for tiny screens** — one column, text labels, content centered on big screens
- **Certificate pinning** — bundles modern root CAs so old Android TLS stacks can reach Supabase

## Download & install

1. Go to [Releases](../../releases) and download `chirp.apk` from the
   latest build.
2. On the phone, allow installs from unknown sources
   (old Android: *Settings → Applications → Unknown sources*).
3. Open the APK and install. An internet connection is required —
   Chirp talks to its Supabase backend.

The same APK is produced by every GitHub Actions build
(`build-<number>` releases are created automatically on each push).

## Server notes

- All media (avatars, covers, photos, videos, voice notes, chat photos)
  uses the `post-images` storage bucket. Voice notes upload as
  `audio/amr`; if the bucket rejects that type, the app retries with a
  type the bucket already allows, so it works without changes. To store
  the correct type, add `audio/amr` to the bucket's allowed MIME types
  in the Supabase dashboard.
- The in-app "new version" notice reads `app_info`. Set
  `latest_version_code` to `18` and `latest_version_name` to `0.9` in
  the Supabase table editor to announce this version.

## How it works

```
src/app/chirp/old/
├── MainActivity.java   all screens & UI (feed, post, profile, people, chats, notifications, ...)
├── Api.java            accounts, posts, messages, lists, communities, admin, media
├── Http.java           HTTPS to Supabase via BouncyCastle TLS
└── Certs.java          certificate chain checker
```

- Package `app.chirp.old`, minSdk **8**, targetSdk **10** (by design,
  so it installs on Android 2.2+).
- Old Android TLS stacks cannot talk to modern Supabase, so `Http.java`
  bundles **BouncyCastle TLS** and repackages it for min-api 8.
- `Api.java` uses Supabase Auth and the REST API (`post_feed`,
  `post_feed_following`, `profile_stats`, `messages`,
  `conversation_list`, `notification_list`, `poll_view`, `report_list`,
  `bookmarks`, `lists`, `communities`, and the SQL functions in the
  project).
- `app.sh` is the single build script GitHub runs. It carries copies of
  `AndroidManifest.xml` and the Java files in heredocs. After changing
  files in `src/` or `AndroidManifest.xml`, run `python3 make_app_sh.py`
  to write the changes into `app.sh`.
