-- Chirp guest posting - Step 1 only.
-- Paste ALL of this into Supabase Dashboard -> SQL Editor -> Run.
-- (Safe to run more than once.)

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
