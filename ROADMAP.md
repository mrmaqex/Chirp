# Chirp — wanted features (Next Update)

Planned features from the project announcement, plus requests from
Sirpa (Finnish chat: "pienten kuvien lataamista" = uploading small
pictures, "guest-postaamista niinku esim ircissä on" = guest-posting
like on IRC).

The last column answers: does this need changes on the Supabase
server side, or only in the app (`app.sh` / `src/`)? Remember:
`app.sh` only contains the phone side. The Supabase tables, views,
policies, Storage and the `chirp-auth` Edge Function live in the
Supabase dashboard — they are not in this repo.

| Wanted feature | Supabase server change needed? |
| --- | --- |
| **Purple-blue theme** — done in 0.6 | No — app only (colors in `MainActivity.java`) |
| Profile pictures | **Yes** — Storage bucket + `avatar_url` column + policies |
| Small picture uploads in posts (Sirpa) | **Yes** — Storage bucket + post image column/table + size/type rules |
| Guest posting like IRC (Sirpa) | **Yes, the big one** — see notes below |
| More profile customization options | Yes, if new fields (new columns) |
| Improved profile editing | Partly — display name/bio already exist; new fields need columns |
| Additional account settings | Yes — usually extends `chirp-auth` / Supabase Auth |
| More control over personal account information | Yes — server-side account functions |
| Improved account management | Yes — server-side account functions |
| More account preferences | Depends: saved only on phone = no; synced = yes |
| Better login and registration experience | Mostly app; forgot-password needs Supabase Auth email setup |
| Improved password and account settings | Yes — password change/reset via server auth |
| Search for other users | Probably no — query existing `profiles` (test RLS first) |
| Improved user discovery | Probably no — lists/queries in the app |
| More timeline options (e.g. following-only feed) | Probably no — query existing posts/follows |
| Better post interactions | Mostly app; new interaction types may need tables |
| Additional social networking functionality | Depends on the feature |
| Improved user interface | No — app only |
| Better navigation | No — app only |
| Improved error messages | Mostly app (shows server error text better) |
| Performance optimizations | Both possible; app-side first |
| General bug fixes | Depends on the bug |

## Guest posting (IRC-style) — needs a design decision

Today every post needs a logged-in user: the server expects
`author_id` of an authenticated account. IRC guest posting is
different: pick a nickname, post immediately, no account.

Options, easiest/safest first:

1. **Anonymous Supabase users** — the app signs in anonymously in the
   background; guests can post and like, but cannot edit profile or
   follow. Moderate server work (enable anonymous auth, same tables).
2. **Edge Function endpoint** — a new `guest-post` function accepting
   nickname + text, inserting with the service role after rate-limit /
   profanity / spam checks. Most control, most server work.
3. **Separate guest table** — guests post into their own table shown
   in the timeline. Keeps real accounts clean, extra query work.

All options need anti-spam thinking (rate limits, max length already
1000 chars in the app, maybe a word filter). IRC has moderators and
kick/ban; a public guest feed without any of that gets spam fast.
Decide the rules with Sirpa before building it.

## Profile pictures / small images

Old phones (Android 2.x) can pick and downscale small images, but
uploading needs: a Supabase Storage bucket, upload/download policies,
an `avatar_url` (and maybe `image_url`) column, and small-size limits
(e.g. max 300x300, JPEG only) so old phones and the server stay fast.
