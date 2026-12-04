-- A recipient accepts a short-lived, email-bound invitation with their own account.
-- Only stress predictions and alert events become readable to an active recipient.
-- Chat, feedback, checklist, profile inputs, and account settings stay owner-only.

create table public.dashboard_share_invites (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    recipient_email text not null,
    relationship text not null check (relationship in ('family', 'clinician')),
    token_hash text not null unique check (token_hash ~ '^[0-9a-f]{64}$'),
    created_at timestamptz not null default now(),
    invite_expires_at timestamptz not null,
    access_duration_days smallint not null check (access_duration_days in (7, 30)),
    accepted_by uuid references auth.users(id) on delete set null,
    accepted_at timestamptz,
    revoked_at timestamptz,
    constraint dashboard_share_invite_email_normalized
        check (recipient_email = lower(btrim(recipient_email))),
    constraint dashboard_share_invite_dates
        check (invite_expires_at > created_at)
);

create index dashboard_share_invites_owner_idx
    on public.dashboard_share_invites(owner_id, created_at desc);

create table public.dashboard_shares (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    viewer_id uuid not null references auth.users(id) on delete cascade,
    owner_label text not null,
    viewer_email text not null,
    relationship text not null check (relationship in ('family', 'clinician')),
    accepted_at timestamptz not null default now(),
    access_expires_at timestamptz not null,
    revoked_at timestamptz,
    unique (owner_id, viewer_id),
    check (owner_id <> viewer_id)
);

create index dashboard_shares_viewer_idx
    on public.dashboard_shares(viewer_id, access_expires_at);

alter table public.dashboard_share_invites enable row level security;
alter table public.dashboard_shares enable row level security;

grant select, insert on public.dashboard_share_invites to authenticated;
grant select on public.dashboard_shares to authenticated;

create policy dashboard_share_invites_owner_select
    on public.dashboard_share_invites for select to authenticated
    using ((select auth.uid()) = owner_id);

create policy dashboard_share_invites_owner_insert
    on public.dashboard_share_invites for insert to authenticated
    with check (
        (select auth.uid()) = owner_id
        and accepted_by is null and accepted_at is null and revoked_at is null
        and invite_expires_at > now() and invite_expires_at <= now() + interval '48 hours'
        and access_duration_days in (7, 30)
    );

create policy dashboard_shares_participant_select
    on public.dashboard_shares for select to authenticated
    using ((select auth.uid()) = owner_id or (select auth.uid()) = viewer_id);

-- Execute privilege is restricted below. The function checks the authenticated, confirmed
-- recipient email before creating a grant. A forwarded URL cannot be redeemed by another user.
create or replace function public.accept_dashboard_share(p_token_hash text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_user_id uuid := auth.uid();
    v_email text;
    v_invite public.dashboard_share_invites%rowtype;
    v_share_id uuid;
    v_owner_label text;
begin
    if v_user_id is null or p_token_hash !~ '^[0-9a-f]{64}$' then
        return null;
    end if;

    select lower(email) into v_email
    from auth.users
    where id = v_user_id and email_confirmed_at is not null;
    if v_email is null then return null; end if;

    select * into v_invite
    from public.dashboard_share_invites
    where token_hash = p_token_hash
    for update;

    if not found or v_invite.recipient_email <> v_email
       or v_invite.owner_id = v_user_id
       or v_invite.revoked_at is not null
       or v_invite.accepted_at is not null
       or v_invite.invite_expires_at <= now() then
        return null;
    end if;

    select coalesce(nullif(btrim(p.display_name), ''), u.email, 'StressGuard member')
    into v_owner_label
    from auth.users u
    left join public.profiles p on p.id = u.id
    where u.id = v_invite.owner_id;

    insert into public.dashboard_shares
        (owner_id, viewer_id, owner_label, viewer_email, relationship, access_expires_at)
    values
        (v_invite.owner_id, v_user_id, v_owner_label, v_email,
         v_invite.relationship, now() + make_interval(days => v_invite.access_duration_days))
    on conflict (owner_id, viewer_id) do update
        set owner_label = excluded.owner_label,
            viewer_email = excluded.viewer_email,
            relationship = excluded.relationship,
            accepted_at = now(),
            access_expires_at = excluded.access_expires_at,
            revoked_at = null
    returning id into v_share_id;

    update public.dashboard_share_invites
    set accepted_by = v_user_id, accepted_at = now()
    where id = v_invite.id;

    return v_share_id;
end;
$$;

-- A signed-in recipient can inspect the invitation before deciding to accept it.
create or replace function public.preview_dashboard_share(p_token_hash text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_user_id uuid := auth.uid();
    v_email text;
    v_invite public.dashboard_share_invites%rowtype;
begin
    if v_user_id is null or p_token_hash !~ '^[0-9a-f]{64}$' then
        return null;
    end if;

    select lower(email) into v_email
    from auth.users
    where id = v_user_id and email_confirmed_at is not null;

    select * into v_invite
    from public.dashboard_share_invites
    where token_hash = p_token_hash
      and recipient_email = v_email
      and owner_id <> v_user_id
      and accepted_at is null and revoked_at is null
      and invite_expires_at > now();
    if not found then return null; end if;

    return jsonb_build_object(
        'owner_label', (
            select coalesce(nullif(btrim(p.display_name), ''), u.email, 'StressGuard member')
            from auth.users u left join public.profiles p on p.id = u.id
            where u.id = v_invite.owner_id
        ),
        'relationship', v_invite.relationship,
        'access_duration_days', v_invite.access_duration_days
    );
end;
$$;

create or replace function public.revoke_dashboard_share(p_share_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
begin
    update public.dashboard_shares
    set revoked_at = now()
    where id = p_share_id and owner_id = auth.uid() and revoked_at is null;
    return found;
end;
$$;

create or replace function public.leave_dashboard_share(p_share_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
begin
    update public.dashboard_shares
    set revoked_at = now()
    where id = p_share_id and viewer_id = auth.uid() and revoked_at is null;
    return found;
end;
$$;

create or replace function public.revoke_dashboard_invite(p_invite_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
begin
    update public.dashboard_share_invites
    set revoked_at = now()
    where id = p_invite_id and owner_id = auth.uid()
      and accepted_at is null and revoked_at is null;
    return found;
end;
$$;

revoke all on function public.accept_dashboard_share(text) from public, anon;
revoke all on function public.preview_dashboard_share(text) from public, anon;
revoke all on function public.revoke_dashboard_share(uuid) from public, anon;
revoke all on function public.leave_dashboard_share(uuid) from public, anon;
revoke all on function public.revoke_dashboard_invite(uuid) from public, anon;
grant execute on function public.accept_dashboard_share(text) to authenticated;
grant execute on function public.preview_dashboard_share(text) to authenticated;
grant execute on function public.revoke_dashboard_share(uuid) to authenticated;
grant execute on function public.leave_dashboard_share(uuid) to authenticated;
grant execute on function public.revoke_dashboard_invite(uuid) to authenticated;

create policy stress_predictions_shared_select
    on public.stress_predictions for select to authenticated
    using (exists (
        select 1 from public.dashboard_shares s
        where s.owner_id = stress_predictions.user_id
          and s.viewer_id = (select auth.uid())
          and s.revoked_at is null and s.access_expires_at > now()
    ));

create policy alert_events_shared_select
    on public.alert_events for select to authenticated
    using (exists (
        select 1 from public.dashboard_shares s
        where s.owner_id = alert_events.user_id
          and s.viewer_id = (select auth.uid())
          and s.revoked_at is null and s.access_expires_at > now()
    ));

-- Aggregation stays in Postgres so a busy watch cannot silently truncate the week at
-- the API's row limit. This invoker function still obeys the prediction RLS policy.
create or replace function public.shared_weekly_stress(p_share_id uuid)
returns table(day date, reading_count bigint, stressed_count bigint)
language sql
security invoker
set search_path = ''
as $$
    select (p.recorded_at at time zone 'UTC')::date,
           count(*),
           count(*) filter (where lower(replace(replace(btrim(p.label), '-', '_'), ' ', '_')) in ('stressed', 'high_stress'))
    from public.dashboard_shares s
    join public.stress_predictions p on p.user_id = s.owner_id
    where s.id = p_share_id and s.viewer_id = auth.uid()
      and s.revoked_at is null and s.access_expires_at > now()
      and p.recorded_at >= now() - interval '7 days'
    group by 1 order by 1;
$$;

revoke all on function public.shared_weekly_stress(uuid) from public, anon;
grant execute on function public.shared_weekly_stress(uuid) to authenticated;
