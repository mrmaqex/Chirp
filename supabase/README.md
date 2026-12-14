# Chirp v0.7 — Supabase setup (one time)

The app already works without this setup (old server). Run these steps
in the **Supabase Dashboard** to turn on profile pictures, photo posts,
view counts, extra profile fields and guest posting. Nothing here
changes existing accounts or posts.

## Easiest steps

1. Open your Supabase project → **SQL Editor** → New query.
2. Paste all of `v0.7_setup.sql` **PART 1** → **Run**.
   This adds: `avatar_url`, `location`, `website` on profiles;
   `image_url`, `views` on posts; the `guest_posts` table; the
   `avatars` and `post-images` storage buckets; and the view counter.
3. (Guest posting only) Dashboard → **Edge Functions** → Create function
   named `chirp-guest` → paste `chirp-guest/index.ts` → **Deploy**.
4. Done. Test in the app: change your profile photo, attach a photo to
   a post, open a post (views go up), post as guest, then check the
   **Guests** tab in the feed.

## Optional: photos inside feed posts

If post photos upload fine but don't *show* in the feed, the
`post_feed` view needs the new columns. Read the warning in
`v0.7_setup.sql` PART 2, compare with your real view, then run it.

## Notes

- Profile pictures show everywhere once `avatar_url` exists; until
  then the app shows a coloured initial tile instead. Same for
  location/website fields in Edit profile.
- Guest posts are **not** moderated automatically beyond a tiny word
  list and a 3-per-minute limit per nickname. Delete spam rows in
  Dashboard → Table Editor → `guest_posts`. Consider turning guest
  posting off again if it fills with spam.
- Password reset emails need **Authentication → Emails** enabled in
  the dashboard (usually on by default).
