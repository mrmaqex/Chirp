# Chirp

![version](https://img.shields.io/badge/version-0.7.4-blueviolet) ![minSdk](https://img.shields.io/badge/Android-2.2%2B%20(API%208)-green) ![backend](https://img.shields.io/badge/backend-Supabase-3ECF8E)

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

## Features (v0.7.4)

- **Accounts** — sign up / log in with username *or* email, show/hide
  password, forgot-password email, change password in settings
- **Timeline** — All posts / Following / Guests tabs, correct relative
  times (*just now · 1 minute ago · 1 hour ago · 1 day ago · date*),
  view counts
- **Posts** — up to 1000 characters, **♥ inline like** right in the
  feed (no need to open the post), replies, delete your own posts,
  **photo attachments** shown in feed and post view
- **Profiles** — avatar photo upload, display name, bio, location and
  website editing, follower/following/post counts, verified owner badge
- **People** — search users, discover people to follow,
  follow/unfollow, full **Following** and **Followers** lists
- **Navigation** — slide-in menu from the right edge (or Menu button),
  and a dedicated clean compose screen (tap **Post something** in the
  feed) with live character counter and photo picker
- **Guest posting (IRC-style)** — guest compose screen is in the app;
  server enablement (SQL + Edge Function in `supabase/`) is planned
  for a future update
- **Built for tiny screens** — every screen scrolls as one page,
  44–48dp touch targets, text-only labels (no emoji glyphs that old
  phone fonts are missing)

## Download & install

1. Go to [Releases](../../releases) and download `chirp.apk` from the
   latest build.
2. On the phone, allow installs from unknown sources
   (old Android: *Settings → Applications → Unknown sources*).
3. Open the APK and install. An internet connection is required —
   Chirp talks to its Supabase backend.

The same APK is produced by every GitHub Actions build
(`build-<number>` releases are created automatically on each push).

## Build from source

```sh
bash app.sh        # builds + signs out/chirp.apk
# bash build.sh    # identical file, same result
```

Needs an Android SDK (build-tools + a platform `android.jar`),
`javac`, `curl` and `zip`. The script downloads BouncyCastle,
compiles with `--min-api 8` and produces a v1-signed APK
(dev keystore `build/chirp.jks`, password `android`).

On GitHub, Actions runs `bash app.sh` and publishes the APK —
that's how the release builds above are made.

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

### ⚠️ `app.sh` embeds copies of the sources

`app.sh`/`build.sh` carry the Java files inside shell heredocs (one
file in → APK out, which is how GitHub builds it). **Never edit the
copies inside `app.sh` by hand.** The workflow is:

```sh
# 1. edit files in src/
# 2. regenerate the build scripts:
python3 tools/make_app_sh.py
# 3. commit app.sh + build.sh together with the .java changes
```

## Backend (Supabase)

The client talks to an existing Supabase project (host + anon key in
`Http.java`). Server pieces that live in the Supabase dashboard:
tables `posts`, `likes`, `follows`, `profiles`, views `post_feed` /
`profile_stats`, RLS policies, and the `chirp-auth` Edge Function.

Optional v0.7 server features (profile pictures, photo posts, view
counts, guest posting) are prepared in [`supabase/`](supabase/) —
see [supabase/README.md](supabase/README.md) for the paste-in setup.
The app degrades gracefully without them (initial-letter avatars,
text-only posts).

## Project layout

```
app.sh / build.sh        self-contained build scripts (generated)
src/app/chirp/old/       Android sources (Http / Api / MainActivity)
supabase/                optional server setup (SQL + chirp-guest function)
tools/make_app_sh.py     regenerates app.sh/build.sh from src/
ROADMAP.md               feature roadmap (planned vs done)
.github/workflows/       GitHub Actions: build APK + publish release
```

## Roadmap

See [ROADMAP.md](ROADMAP.md). Next up: enable guest posting on the
server, then polish and bug-fixes from real-device testing.

---

*Chirp — Twitter, for the phones everyone else forgot.*
