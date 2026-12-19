-- parclips database setup
-- Paste this whole file into Supabase: SQL Editor > New query > Run.
-- Safe to run again: it only creates what's missing.

create table if not exists public.clips (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null default auth.uid() references auth.users (id) on delete cascade,
  content     text not null check (char_length(content) between 1 and 20000),
  kind        text not null default 'text' check (kind in ('text', 'link')),
  pinned      boolean not null default false,
  device      text not null default 'Phone' check (char_length(device) <= 80),
  created_at  timestamptz not null default now()
);

create index if not exists clips_user_created_idx on public.clips (user_id, created_at desc);

-- Row level security: every account sees and changes only its own clips.
alter table public.clips enable row level security;

drop policy if exists "read own clips" on public.clips;
create policy "read own clips" on public.clips
  for select to authenticated using (user_id = auth.uid());

drop policy if exists "add own clips" on public.clips;
create policy "add own clips" on public.clips
  for insert to authenticated with check (user_id = auth.uid());

drop policy if exists "change own clips" on public.clips;
create policy "change own clips" on public.clips
  for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "delete own clips" on public.clips;
create policy "delete own clips" on public.clips
  for delete to authenticated using (user_id = auth.uid());

-- Nobody signed out gets anything.
revoke all on public.clips from anon;
grant select, insert, update, delete on public.clips to authenticated;

-- Live updates for the web app and the keyboard.
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'clips'
  ) then
    alter publication supabase_realtime add table public.clips;
  end if;
end $$;

-- Deletes need the old row's user_id so realtime can route them to the right account.
alter table public.clips replica identity full;
