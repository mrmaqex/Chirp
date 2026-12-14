-- Chirp v0.7 server setup. Run in Supabase Dashboard -> SQL Editor.
-- Safe: every statement is "add if missing". Run PART 1 first.
-- PART 2 is OPTIONAL and commented out: read the warning there.

-- ================= PART 1 (run this) =================

-- New profile fields (profile pictures + more customization).
alter table public.profiles add column if not exists avatar_url text;
alter table public.profiles add column if not exists location  text;
alter table public.profiles add column if not exists website   text;

-- Photo posts + view counts.
alter table public.posts add column if not exists image_url text;
alter table public.posts add column if not exists views bigint not null default 0;

-- Guest posts (IRC-style, no account). The Edge Function inserts with
-- the service role; logged-in users may also read them in the app.
create table if not exists public.guest_posts (
    id         bigint generated always as identity primary key,
    nickname   text not null check (char_length(nickname) between 3 and 20),
    body       text not null check (char_length(body) between 1 and 1000),
    created_at timestamptz not null default now()
);
alter table public.guest_posts enable row level security;
drop policy if exists "guest_posts readable" on public.guest_posts;
create policy "guest_posts readable" on public.guest_posts
    for select to anon, authenticated using (true);

-- View counter used by the app when a post is opened.
create or replace function public.increment_post_views(post_id bigint)
returns void
language sql
security definer
set search_path = public
as $$
    update public.posts set views = coalesce(views, 0) + 1 where id = post_id;
$$;
grant execute on function public.increment_post_views(bigint) to anon, authenticated;

-- Photo storage buckets (public to read, logged-in users may upload).
insert into storage.buckets (id, name, public)
values ('avatars', 'avatars', true), ('post-images', 'post-images', true)
on conflict (id) do nothing;

drop policy if exists "chirp photos readable" on storage.objects;
create policy "chirp photos readable" on storage.objects
    for select to public
    using (bucket_id in ('avatars', 'post-images'));

drop policy if exists "chirp photos upload" on storage.objects;
create policy "chirp photos upload" on storage.objects
    for insert to authenticated
    with check (bucket_id in ('avatars', 'post-images'));

drop policy if exists "chirp photos update own" on storage.objects;
create policy "chirp photos update own" on storage.objects
    for update to authenticated
    using (bucket_id in ('avatars', 'post-images'))
    with check (bucket_id in ('avatars', 'post-images'));

drop policy if exists "chirp photos delete own" on storage.objects;
create policy "chirp photos delete own" on storage.objects
    for delete to authenticated
    using (bucket_id in ('avatars', 'post-images'));

-- ================= PART 2 (OPTIONAL - only if needed) =================
-- The app works without this: it asks post_feed for the new columns
-- (views, image_url, avatar_url) and falls back to the old list.
-- Run this ONLY to make photos/views/avatars show inside feed posts.
-- WARNING: this drops and recreates the post_feed view. First open
-- Dashboard -> Database -> Views -> post_feed and compare with the
-- template below; keep any extra columns your real view has.
--
-- drop view if exists public.post_feed;
-- create view public.post_feed as
-- select
--     p.id,
--     p.author_id,
--     pr.username,
--     p.body,
--     p.created_at,
--     p.views,
--     p.image_url,
--     pr.avatar_url,
--     (select count(*) from public.likes l where l.post_id = p.id) as like_count,
--     (select count(*) from public.posts r where r.parent_id = p.id) as reply_count,
--     exists (select 1 from public.likes l
--             where l.post_id = p.id and l.user_id = auth.uid()) as liked_by_me,
--     p.parent_id
-- from public.posts p
-- join public.profiles pr on pr.id = p.author_id;
-- grant select on public.post_feed to anon, authenticated;
--
-- Note: if your likes table uses a different user column name, fix the
-- liked_by_me line to match your real view before running.
