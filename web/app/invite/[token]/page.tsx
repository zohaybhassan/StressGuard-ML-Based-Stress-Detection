import { createHash } from "node:crypto";

import { ArrowRight, CheckCircle, Heart, LockKey, UsersThree } from "@phosphor-icons/react/dist/ssr";
import type { Metadata } from "next";
import Link from "next/link";
import { headers } from "next/headers";

import { acceptInviteAction } from "@/app/(protected)/sharing/actions";
import { BrandLockup } from "@/components/brand/brand-lockup";
import { getPasswordGate } from "@/lib/auth/password-gate";
import { androidInviteIntentUrl } from "@/lib/sharing/invite-links";
import { createSupabaseServerClient } from "@/lib/supabase/server";

import styles from "./invite.module.css";

type Props = { params: Promise<{ token: string }> };
type Preview = { owner_label: string; relationship: "family" | "clinician"; access_duration_days: number };

export const dynamic = "force-dynamic";
export const revalidate = 0;
export const metadata: Metadata = { title: "Dashboard invitation | StressGuard", robots: { index: false, follow: false } };

export default async function InvitePage({ params }: Props) {
  const { token } = await params;
  const validToken = /^[0-9a-f]{64}$/.test(token);
  const invitePath = `/invite/${encodeURIComponent(token)}`;
  const signInPath = `/auth?next=${encodeURIComponent(invitePath)}`;
  const isAndroid = /\bAndroid\b/i.test((await headers()).get("user-agent") ?? "");
  const appHref = isAndroid ? androidInviteIntentUrl(token) : null;
  const gate = await getPasswordGate();
  let preview: Preview | null = null;

  if (validToken && gate.user && gate.passwordSet) {
    const client = await createSupabaseServerClient();
    if (client) {
      const hash = createHash("sha256").update(token).digest("hex");
      const { data, error } = await client.rpc("preview_dashboard_share", { p_token_hash: hash });
      if (!error && data && typeof data === "object" && !Array.isArray(data)) {
        const value = data as Record<string, unknown>;
        if (typeof value.owner_label === "string" && (value.relationship === "family" || value.relationship === "clinician") && (value.access_duration_days === 7 || value.access_duration_days === 30)) {
          preview = value as Preview;
        }
      }
    }
  }

  return (
    <main className={styles.page}>
      <div className={styles.wrap}>
        <header className={styles.header}><BrandLockup /><Link href="/">About StressGuard</Link></header>
        <section className={styles.card} aria-labelledby="invite-title">
          <span className={styles.icon}><UsersThree size={30} aria-hidden /></span>
          {preview ? (
            <>
              <p className={styles.eyebrow}>Private dashboard invitation</p>
              <h1 id="invite-title">{preview.owner_label} invited you to view their wellness dashboard</h1>
              <p className={styles.intro}>You can accept this invitation using your StressGuard account. You do not need a smartwatch or the mobile app.</p>
              <div className={styles.details}>
                <div><CheckCircle size={20} aria-hidden /><span><strong>Read-only access</strong> You can see synced stress estimates, heart rate, steps, sleep hours, a seven-day trend, and recent alerts.</span></div>
                <div><LockKey size={20} aria-hidden /><span><strong>Time limited</strong> Access lasts {preview.access_duration_days} days from acceptance. The owner can revoke it earlier, and you can leave at any time.</span></div>
                <div><Heart size={20} aria-hidden /><span><strong>Personal wellness data</strong> These estimates are not a medical diagnosis or live monitoring.</span></div>
              </div>
              <p className={styles.note}>Invitation type: {preview.relationship === "clinician" ? "Clinician" : "Family or caregiver"}. StressGuard does not verify professional credentials.</p>
              <div className={styles.actions}>
                {appHref && <a className={styles.button} href={appHref}>Open in StressGuard app <ArrowRight size={18} aria-hidden /></a>}
                <form action={acceptInviteAction}><input type="hidden" name="token" value={token} /><button className={appHref ? styles.secondaryButton : styles.button} type="submit">{appHref ? "Accept and continue on web" : "Accept and open dashboard"} <ArrowRight size={18} aria-hidden /></button></form>
              </div>
              <Link className={styles.quietLink} href="/sharing">Decide later</Link>
            </>
          ) : !gate.user ? (
            <>
              <p className={styles.eyebrow}>Private dashboard invitation</p>
              <h1 id="invite-title">Sign in to review your invitation</h1>
              <p className={styles.intro}>Only the invited email account can view and accept this link. You can create a free StressGuard account if you do not have one. No smartwatch is needed.</p>
              <div className={styles.actions}>
                {appHref && <a className={styles.button} href={appHref}>Open in StressGuard app <ArrowRight size={18} aria-hidden /></a>}
                <Link className={appHref ? styles.secondaryButton : styles.button} href={signInPath}>{appHref ? "Continue on web" : "Sign in or create an account"} <ArrowRight size={18} aria-hidden /></Link>
              </div>
            </>
          ) : !gate.passwordSet ? (
            <>
              <h1 id="invite-title">Finish setting up your account</h1>
              <p className={styles.intro}>Set your password, then return to this invitation to review it.</p>
              <div className={styles.actions}>
                {appHref && <a className={styles.button} href={appHref}>Open in StressGuard app <ArrowRight size={18} aria-hidden /></a>}
                <Link className={appHref ? styles.secondaryButton : styles.button} href={signInPath}>{appHref ? "Continue on web" : "Continue account setup"} <ArrowRight size={18} aria-hidden /></Link>
              </div>
            </>
          ) : (
            <>
              <h1 id="invite-title">Invitation unavailable</h1>
              <p className={styles.intro}>This link may have expired, been cancelled, or been sent to another email account. Ask the owner for a new invitation if needed.</p>
              <Link className={styles.button} href="/sharing">Go to sharing <ArrowRight size={18} aria-hidden /></Link>
            </>
          )}
        </section>
      </div>
    </main>
  );
}
