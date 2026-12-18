# Chirp

![version](https://img.shields.io/badge/version-0.8.1-blueviolet) ![minSdk](https://img.shields.io/badge/Android-2.2%2B%20(API%208)-green) ![backend](https://img.shields.io/badge/backend-Supabase-3ECF8E)

**A Twitter-style social app built for very old Android phones.**
Modern social features — accounts, posts, likes, replies, photos,
profiles and follows — running on devices from the Android 2.2 era,
with a purple-blue theme.

> Created by **@mrmaqex_founder** (verified owner account — look for
> the blue checkmark in the app).
>
> Tested on real hardware: **Vodafone Smart 2 / Samsung Galaxy Prevail
> (Android 2.3)**.

## Screenshots

<p align="center">
  <img src="screenshots/profile.jpg" width="300" alt="Chirp profile on a Vodafone Smart 2 (Android 2.3) — @mrmaqex_founder with verified badge">
</p>

<p align="center"><i>Running on real hardware: Vodafone Smart 2, Android 2.3.</i></p>

## What's working (v0.8.1)

- **Accounts** — sign up / log in with username *or* email, show/hide password, forgot-password email, change password in settings
- **Timeline** — All posts / Following / Guests / Popular tabs, correct relative times (*just now · 1 minute ago · 1 hour ago · 1 day ago · date*), view counts
- **Posts** — up to 1000 characters, **♥ inline like** right in the feed, replies, delete your own posts with 5-second undo, **edit posts** (within 15 min), **photo attachments** (up to 5 MB, thumbnails in feed), **video attachments** (up to 4 MB, 20s)
- **Profiles** — round avatar photo upload, display name, bio, location and website editing, follower/following/post counts, verified owner badge, **custom profile accent color**, **pinned post**
- **People** — search users, discover people to follow, follow/unfollow, full **Following** and **Followers** lists
- **Mentions** — type `@` to search and insert usernames while composing
- **Drafts** — save multiple drafts, load them later from the compose screen
- **Photos** — full-screen photo viewer with zoom + save button, EXIF orientation handling
- **Themes** — light / dark / AMOLED / high-contrast, adjustable text size
- **Low-data mode** — load images only when tapped
- **Navigation** — slide-in menu from the right edge (or Menu button), dedicated clean compose screen with live character counter, photo/video/camera buttons
- **Guest posting (IRC-style)** — guest compose screen is in the app; server enablement (SQL + Edge Function in `supabase/`) is planned for a future update
- **Built for tiny screens** — every screen scrolls as one page, 44–48dp touch targets, text-only labels (no emoji glyphs that old phone fonts are missing)
- **Certificate pinning** — bundles modern root CAs so old Android TLS stacks can reach Supabase

## Coming in v0.9 beta

- **Direct messages / texting** — private conversations between users
- **Push notifications** — real-time alerts for likes, replies, follows, DMs
- **reposts** 

## Download & install

1. Go to [Releases](../../releases) and download `chirp.apk` from the
   latest build.
2. On the phone, allow installs from unknown sources
   (old Android: *Settings → Applications → Unknown sources*).
3. Open the APK and install. An internet connection is required —
   Chirp talks to its Supabase backend.

The same APK is produced by every GitHub Actions build
(`build-<number>` releases are created automatically on each push).


## How it works

```
src/app/chirp/old/
├── MainActivity.java   all screens & UI (feed, post, profile, people, account)
├── Api.java            accounts, posts, likes, follows, profiles, photos, guests
└── Http.java           HTTPS to Supabase via BouncyCastle TLS
```

- Package `app.chirp.old`, minSdk **8**, targetSdk **10** (by design,
  so it installs on Android 2.2+).
- Old Android TLS stacks cannot talk to modern Supabase, so `Http.java`
  bundles **BouncyCastle TLS** and repackages it for min-api 8.
- `Api.java` uses Supabase Auth (`chirp-auth` Edge Function for
  username/email signup-login, token refresh, password reset/change)
  and the REST API (`post_feed`, `posts`, `likes`, `follows`,
  `profiles`, `profile_stats`).

