"use client";

import { ClipboardText, LinkSimple, UsersThree } from "@phosphor-icons/react";
import { useActionState, useState, useSyncExternalStore } from "react";

import { createInviteAction, type InviteActionState } from "./actions";
import styles from "./sharing.module.css";

const initialState: InviteActionState = { status: "idle", message: "" };
const subscribeToOrigin = () => () => {};

export function InviteForm() {
  const [state, action, pending] = useActionState(createInviteAction, initialState);
  const [copied, setCopied] = useState(false);
  const origin = useSyncExternalStore(subscribeToOrigin, () => window.location.origin, () => "");
  const inviteUrl = state.invitePath ? `${origin}${state.invitePath}` : "";

  async function copyLink() {
    if (!inviteUrl) return;
    try {
      await navigator.clipboard.writeText(inviteUrl);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <section className={styles.invitePanel} aria-labelledby="new-invite-heading">
      <div className={styles.panelHeading}>
        <span className={styles.panelIcon}><UsersThree size={24} aria-hidden /></span>
        <div>
          <h2 id="new-invite-heading">Invite someone you trust</h2>
          <p>They will see your synced stress readings, heart rate, steps, sleep hours, seven-day trend, and alert history. They cannot edit your data.</p>
        </div>
      </div>
      <form action={action} className={styles.inviteForm}>
        <label>
          Recipient email
          <input type="email" name="email" autoComplete="email" placeholder="name@example.com" required />
        </label>
        <div className={styles.formRow}>
          <label>
            Relationship
            <select name="relationship" defaultValue="family">
              <option value="family">Family or caregiver</option>
              <option value="clinician">Clinician</option>
            </select>
          </label>
          <label>
            Access after acceptance
            <select name="duration" defaultValue="7">
              <option value="7">7 days</option>
              <option value="30">30 days</option>
            </select>
          </label>
        </div>
        <p className={styles.helper}>The link expires in 48 hours and works only for this email. The recipient must sign in and accept. You can revoke access at any time. The clinician label does not verify a professional identity.</p>
        {state.message ? (
          <p className={state.status === "error" ? styles.error : styles.success} role={state.status === "error" ? "alert" : "status"}>
            {state.message}
          </p>
        ) : null}
        <button className={styles.primaryButton} type="submit" disabled={pending}>
          <LinkSimple size={18} aria-hidden /> {pending ? "Creating link…" : "Create invite link"}
        </button>
      </form>
      {state.invitePath ? (
        <div className={styles.linkResult}>
          <label htmlFor="created-invite-link">Private invite link</label>
          <div className={styles.copyRow}>
            <input id="created-invite-link" value={inviteUrl} readOnly onFocus={(event) => event.currentTarget.select()} />
            <button type="button" onClick={copyLink}>
              <ClipboardText size={18} aria-hidden /> {copied ? "Copied" : "Copy"}
            </button>
          </div>
          <small>Send this link directly to the invited person. It will not be shown again.</small>
        </div>
      ) : null}
    </section>
  );
}
