-- Faith Bridge 2.0 (app nativa): dispositivos sin cuenta y su uso diario del relé.
-- Solo el servidor accede a estas tablas (RLS activada sin políticas).

create table if not exists public.relay_devices (
  id            uuid primary key default gen_random_uuid(),
  created_at    timestamptz not null default now(),
  last_seen_at  timestamptz not null default now(),
  revoked_at    timestamptz,
  platform      text not null default 'android' check (char_length(platform) <= 20),
  app_version   text check (char_length(app_version) <= 40)
);

create table if not exists public.relay_usage (
  device_id          uuid not null references public.relay_devices(id) on delete cascade,
  day                date not null,
  stt_seconds        numeric(12, 3) not null default 0,
  translation_chars  bigint not null default 0,
  primary key (device_id, day)
);

create index if not exists relay_usage_day_idx on public.relay_usage (day);

alter table public.relay_devices enable row level security;
alter table public.relay_usage   enable row level security;
