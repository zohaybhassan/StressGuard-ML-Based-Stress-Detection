import { ArrowRight, Clock, UsersThree } from "@phosphor-icons/react/dist/ssr";
import Link from "next/link";

import { PageHeader } from "@/components/layout/page-header";
import { createSupabaseServerClient } from "@/lib/supabase/server";
import { revokeInviteAction, revokeShareAction } from "./actions";
import { InviteForm } from "./invite-form";
import { SharedDashboard, type SharedAlert, type SharedPrediction, type WeeklyStress } from "./shared-dashboard";
import styles from "./sharing.module.css";

type SearchParams = Promise<{
  view?: string | string[];
  status?: string | string[];
}>;

export const dynamic = "force-dynamic";
export const revalidate = 0;
export const fetchCache = "force-no-store";

function first(value: string | string[] | undefined) {
  return Array.isArray(value) ? value[0] : value;
}

function dateText(value: string) {
  return new Intl.DateTimeFormat("en-US", {
    timeZone: "UTC", month: "short", day: "numeric", year: "numeric",
  }).format(new Date(value));
}

const notices: Record<string, string> = {
  "invite-revoked": "The unused invitation has been cancelled.",
  "access-revoked": "Access was revoked. The recipient can no longer open your shared data.",
  left: "You left the shared dashboard.",
  "invalid-invite": "This invitation is unavailable for your account, expired, or already used. Ask the owner for a new link.",
  error: "That change could not be completed. Try again.",
};

export default async function SharingPage({ searchParams }: { searchParams: SearchParams }) {
  const params = await searchParams;
  const client = await createSupabaseServerClient();
  if (!client) return <p className={styles.error}>Sharing is unavailable right now.</p>;
  const { data: { user } } = await client.auth.getUser();
  if (!user) return <p className={styles.error}>Sign in to manage sharing.</p>;
  const now = new Date().toISOString();

  const viewId = first(params.view);
  if (viewId) {
    const { data: share, error: shareError } = await client.from("dashboard_shares")
      .select("id,owner_id,viewer_id,owner_label,relationship,access_expires_at,revoked_at")
      .eq("id", viewId).eq("viewer_id", user.id)
      .is("revoked_at", null).gt("access_expires_at", now).maybeSingle();
    if (shareError || !share) {
      return <div className={styles.page}><h1>Shared view unavailable</h1><p>The owner may have revoked access, or the access period has ended.</p><Link href="/sharing">Back to sharing</Link></div>;
    }

    const [latestResult, alertResult, weeklyResult] = await Promise.all([
      client.from("stress_predictions")
        .select("recorded_at,created_at,label,class_index,heart_rate,daily_steps,sleep_hours,out_of_training_range")
        .eq("user_id", share.owner_id).order("recorded_at", { ascending: false }).limit(1).maybeSingle(),
      client.from("alert_events")
        .select("id,fired_at").eq("user_id", share.owner_id)
        .order("fired_at", { ascending: false }).limit(5),
      client.rpc("shared_weekly_stress", { p_share_id: share.id }),
    ]);
    if (latestResult.error || alertResult.error || weeklyResult.error) {
      return <div className={styles.page}><h1>Shared readings could not load</h1><p>Try refreshing this page. Your access has not changed.</p><Link href="/sharing">Back to sharing</Link></div>;
    }
    return <SharedDashboard
      share={share}
      latest={latestResult.data as SharedPrediction | null}
      alerts={(alertResult.data ?? []) as SharedAlert[]}
      weekly={(weeklyResult.data ?? []) as WeeklyStress[]}
    />;
  }

  const [invitesResult, ownedResult, receivedResult] = await Promise.all([
    client.from("dashboard_share_invites")
      .select("id,recipient_email,relationship,created_at,invite_expires_at,access_duration_days,accepted_at,revoked_at")
      .eq("owner_id", user.id).order("created_at", { ascending: false }).limit(30),
    client.from("dashboard_shares")
      .select("id,viewer_email,relationship,accepted_at,access_expires_at,revoked_at")
      .eq("owner_id", user.id).order("accepted_at", { ascending: false }).limit(30),
    client.from("dashboard_shares")
      .select("id,owner_label,relationship,accepted_at,access_expires_at,revoked_at")
      .eq("viewer_id", user.id).order("accepted_at", { ascending: false }).limit(30),
  ]);
  const loadError = Boolean(invitesResult.error || ownedResult.error || receivedResult.error);
  const invites = invitesResult.data ?? [];
  const owned = ownedResult.data ?? [];
  const received = receivedResult.data ?? [];
  const pending = invites.filter((invite) => !invite.accepted_at && !invite.revoked_at && invite.invite_expires_at > now);
  const activeOwned = owned.filter((share) => !share.revoked_at && share.access_expires_at > now);
  const activeReceived = received.filter((share) => !share.revoked_at && share.access_expires_at > now);

  const status = first(params.status);

  return (
    <div className={styles.page}>
      <PageHeader title="Sharing" description="Choose who can see your synced wellness history and review dashboards shared with you." />
      {status && notices[status] ? <p className={status === "error" || status === "invalid-invite" ? styles.error : styles.success} role="status">{notices[status]}</p> : null}
      {loadError ? <p className={styles.error} role="alert">Sharing records could not load. Please try again later.</p> : null}

      <InviteForm />

      <div className={styles.listGrid}>
        <section className={styles.listPanel} aria-labelledby="access-heading">
          <h2 id="access-heading">People with access</h2>
          {activeOwned.length ? <ul className={styles.peopleList}>{activeOwned.map((share) => (
            <li key={share.id}>
              <div><strong>{share.viewer_email}</strong><span>{share.relationship === "clinician" ? "Clinician" : "Family or caregiver"} · Until {dateText(share.access_expires_at)} UTC</span></div>
              <form action={revokeShareAction}><input type="hidden" name="id" value={share.id} /><button type="submit">Revoke</button></form>
            </li>
          ))}</ul> : <p className={styles.empty}>Nobody currently has access to your dashboard.</p>}
        </section>
        <section className={styles.listPanel} aria-labelledby="pending-heading">
          <h2 id="pending-heading">Pending invitations</h2>
          {pending.length ? <ul className={styles.peopleList}>{pending.map((invite) => (
            <li key={invite.id}>
              <div><strong>{invite.recipient_email}</strong><span><Clock size={14} aria-hidden /> Link expires {dateText(invite.invite_expires_at)} UTC</span></div>
              <form action={revokeInviteAction}><input type="hidden" name="id" value={invite.id} /><button type="submit">Cancel</button></form>
            </li>
          ))}</ul> : <p className={styles.empty}>No invitations are waiting for acceptance.</p>}
        </section>
      </div>

      <section className={styles.listPanel} aria-labelledby="received-heading">
        <h2 id="received-heading"><UsersThree size={22} aria-hidden /> Shared with me</h2>
        {activeReceived.length ? <ul className={styles.peopleList}>{activeReceived.map((share) => (
          <li key={share.id}>
            <div><strong>{share.owner_label}</strong><span>Read-only access until {dateText(share.access_expires_at)} UTC</span></div>
            <Link className={styles.openLink} href={`/sharing?view=${share.id}`}>Open view <ArrowRight size={17} aria-hidden /></Link>
          </li>
        ))}</ul> : <p className={styles.empty}>No one has shared a dashboard with you yet. You can view one here without owning a watch.</p>}
      </section>
    </div>
  );
}
