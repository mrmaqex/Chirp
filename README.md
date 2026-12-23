# Chirp

![version](https://img.shields.io/badge/version-0.9-blueviolet) ![minSdk](https://img.shields.io/badge/Android-2.2%2B%20(API%208)-green) ![backend](https://img.shields.io/badge/backend-Supabase-3ECF8E)

**A Twitter-style social app built for very old Android phones.**
Modern social features — accounts, posts, likes, replies, photos,
profiles and follows — running on devices from the Android 2.2 era,
with a purple-blue theme. Version 0.9 keeps the exact 0.8.1 look and
adds messaging, alerts, polls, voice notes and more.

> Created by **@mrmaqex_founder** (verified owner account — look for
> the blue checkmark in the app).
>
> Tested on real hardware: **Vodafone Smart 2 / Samsung Galaxy Prevail
> (Android 2.3)**. Works from Android 2.2 to Android 4 and newer.

## Screenshots

<p align="center">
  <img src="screenshots/profile.jpg" width="300" alt="Chirp profile on a Vodafone Smart 2 (Android 2.3) — @mrmaqex_founder with verified badge">
</p>

<p align="center"><i>Running on real hardware: Vodafone Smart 2, Android 2.3.</i></p>

## What's new in v0.9

- **Messages (private chats)** — conversation list with unread counts, chat screen with bubbles, Message button on profiles, voice notes in chat, delete your own messages
- **Alerts** — likes, replies, follows, follow requests, mentions, reposts and quotes, with unread counts on the home shortcuts
- **Reposts** — Repost / Undo repost on any public post, repost counts in the feed
- **Bookmarks** — Save posts and open them from Saved
- **Polls** — add 2 to 4 options when writing a post, vote, see results
- **Voice notes (audio)** — record up to 30 seconds in the composer or in a chat, play back in the post screen
- **Reports** — report a post or a user with a reason
- **Owner/admin only tools** — hidden from normal users and shown only to admin accounts: open reports, delete reported posts, ban users
- **Search posts + hashtags** — Search tab has People / Posts / Tags, trending hashtags, tappable `#tags` in posts
- **Lists** — private groups of people with their own feed; Add to list on profiles
- **Communities** — create or join a group, post inside it, member list
- **Profile extras** — profile cover photo, pronouns, links, birthday, "Active" (last seen), "Followed by ..." (mutual followers), media gallery
- **Private accounts + follow requests** — private profiles, Requests screen with Accept / Deny
- **More UI customization** — 3 new themes (Sunset, Ocean, Rose), app-wide accent color, content centered on big screens
- Same 0.8.1 layout, colors, home screen and post rows

## Features (from earlier versions, still here)

- **Accounts** — sign up / log in with username *or* email, show/hide password, change password in settings
- **Timeline** — Everyone / Following / Photos & videos / Most liked, correct relative times, view counts
- **Posts** — up to 1000 characters, inline ♥ like, replies, delete your own posts with 5-second undo, edit posts (within 15 min), photo attachments (up to 5 MB, thumbnails), video attachments (up to 4 MB, 20s)
- **Profiles** — round avatar photo upload, display name, bio, location and website editing, follower/following/post counts, verified owner badge, custom profile accent color, pinned post
- **People** — search users, suggestions, follow/unfollow, Following and Followers lists
- **Drafts** — save multiple drafts, load them later from the compose screen
- **Photos** — full-screen photo viewer with zoom + save button, EXIF orientation handling
- **Themes** — light / dark / AMOLED / high-contrast plus more, adjustable text size
- **Low-data mode** — load images only when tapped
- **Built for tiny screens** — one column, 44–48dp touch targets, text labels only, and content stays centered on big screens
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

- All media (avatars, covers, photos, videos, voice notes) uses the
  `post-images` storage bucket. Voice notes upload as `audio/amr`; if
  the bucket rejects that type, the app retries with a type the bucket
  already allows, so it works without changes. To store the correct
  type, add `audio/amr` to the bucket's allowed MIME types in the
  Supabase dashboard.
- The in-app "new version" notice reads `app_info`. Set
  `latest_version_code` to `13` and `latest_version_name` to `0.9` in
  the Supabase table editor to announce this version.

## How it works

```
src/app/chirp/old/
├── MainActivity.java   all screens & UI (feed, post, profile, people, messages, alerts, ...)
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
