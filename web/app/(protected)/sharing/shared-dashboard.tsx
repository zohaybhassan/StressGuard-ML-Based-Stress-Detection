import { ArrowLeft, Bell, Clock, Heart, MoonStars, Steps } from "@phosphor-icons/react/dist/ssr";
import Link from "next/link";

import { isStressedPrediction } from "@/lib/dashboard/metrics";

import { leaveShareAction } from "./actions";
import styles from "./sharing.module.css";

export type SharedPrediction = {
  recorded_at: string;
  created_at: string;
  label: string;
  class_index: number;
  heart_rate: number;
  daily_steps: number;
  sleep_hours: number;
  out_of_training_range: boolean;
};

export type SharedAlert = { id: number; fired_at: string };
export type WeeklyStress = { day: string; reading_count: number; stressed_count: number };

type Props = {
  share: { id: string; owner_label: string; access_expires_at: string; relationship: string };
  latest: SharedPrediction | null;
  alerts: SharedAlert[];
  weekly: WeeklyStress[];
};

function utcDate(value: string, includeTime = false) {
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return "Unknown date";
  return new Intl.DateTimeFormat("en-US", {
    timeZone: "UTC",
    month: "short",
    day: "numeric",
    ...(includeTime ? { hour: "numeric", minute: "2-digit" } : {}),
  }).format(date);
}

function sevenDays(rows: WeeklyStress[]) {
  const byDay = new Map(rows.map((row) => [row.day, row]));
  const today = new Date();
  return Array.from({ length: 7 }, (_, index) => {
    const day = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate() - 6 + index));
    const key = day.toISOString().slice(0, 10);
    return { key, value: byDay.get(key) ?? null };
  });
}

export function SharedDashboard({ share, latest, alerts, weekly }: Props) {
  const stressed = latest ? isStressedPrediction(latest) : false;
  const days = sevenDays(weekly);
  return (
    <div className={styles.page}>
      <Link className={styles.backLink} href="/sharing"><ArrowLeft size={17} aria-hidden /> Shared with me</Link>
      <div className={styles.sharedHeader}>
        <div>
          <h1>{share.owner_label}&apos;s wellness view</h1>
          <p>Read-only history shared with you. Access ends {utcDate(share.access_expires_at, true)} UTC.</p>
        </div>
        <form action={leaveShareAction}>
          <input type="hidden" name="id" value={share.id} />
          <button className={styles.quietButton} type="submit">Leave this share</button>
        </form>
      </div>

      <section className={styles.latestPanel} aria-labelledby="shared-latest-heading">
        <div className={styles.panelHeading}>
          <span className={styles.panelIcon}><Heart size={24} aria-hidden /></span>
          <div>
            <h2 id="shared-latest-heading">Latest synced reading</h2>
            <p>Stress estimates come from the owner&apos;s phone. This page does not monitor them live.</p>
          </div>
        </div>
        {latest ? (
          <>
            <div className={styles.readingHeadline}>
              <strong className={stressed ? styles.elevated : styles.calm}>
                {stressed ? "Elevated stress estimate" : "No elevated stress detected"}
              </strong>
              <span><Clock size={17} aria-hidden /> Measured {utcDate(latest.recorded_at, true)} UTC · Uploaded {utcDate(latest.created_at, true)} UTC</span>
            </div>
            <div className={styles.metricRow}>
              <div><Heart size={20} aria-hidden /><span>Heart rate</span><strong>{latest.heart_rate} bpm</strong></div>
              <div><Steps size={20} aria-hidden /><span>Daily steps</span><strong>{latest.daily_steps.toLocaleString()}</strong></div>
              <div><MoonStars size={20} aria-hidden /><span>Sleep used</span><strong>{latest.sleep_hours.toFixed(1)} h</strong></div>
            </div>
            <p className={styles.helper}>Sleep hours may be an assumed value when the phone has no recent sleep record.</p>
            {latest.out_of_training_range ? <p className={styles.caution}>One or more inputs were outside the model&apos;s training range. Interpret this estimate cautiously.</p> : null}
          </>
        ) : <p className={styles.empty}>No readings have synced yet. The owner may be offline or may not have collected data.</p>}
      </section>

      <section className={styles.trendPanel} aria-labelledby="shared-trend-heading">
        <h2 id="shared-trend-heading">Past seven days</h2>
        <p>Share of readings marked elevated, grouped by UTC day. Gaps mean no synced readings.</p>
        <div className={styles.trendList}>
          {days.map(({ key, value }) => {
            const proportion = value && value.reading_count > 0
              ? Math.round((value.stressed_count / value.reading_count) * 100)
              : null;
            return (
              <div className={styles.trendDay} key={key}>
                <span>{utcDate(`${key}T12:00:00Z`)}</span>
                <div className={styles.trendTrack} aria-hidden="true">
                  {proportion !== null ? <span style={{ width: `${proportion}%` }} /> : null}
                </div>
                <strong>{proportion === null ? "No data" : `${proportion}% · ${value?.reading_count} ${value?.reading_count === 1 ? "reading" : "readings"}`}</strong>
              </div>
            );
          })}
        </div>
      </section>

      <section className={styles.alertPanel} aria-labelledby="shared-alerts-heading">
        <h2 id="shared-alerts-heading"><Bell size={21} aria-hidden /> Latest recorded high-stress alerts</h2>
        {alerts.length ? (
          <ul>{alerts.map((alert) => <li key={alert.id}>Alert recorded {utcDate(alert.fired_at, true)} UTC</li>)}</ul>
        ) : <p className={styles.empty}>No high-stress alerts have synced.</p>}
      </section>
      <p className={styles.wellnessNote}>StressGuard provides wellness estimates, not a medical diagnosis. Discuss concerning symptoms with a qualified professional.</p>
    </div>
  );
}
