import {
  Footprints,
  Heartbeat,
  MoonStars,
  Pulse,
  WarningCircle,
} from "@phosphor-icons/react/dist/ssr";
import { getStressPercentage } from "@/lib/dashboard/metrics";
import type { DashboardSnapshot } from "@/lib/dashboard/types";
import { formatDateTime, formatStressLabel } from "./format";
import styles from "./dashboard.module.css";

type StressOverviewProps = {
  snapshot: DashboardSnapshot;
  timeZone: string;
};

function SectionError({ message }: { message: string }) {
  return (
    <div className={styles.inlineError} role="status">
      <WarningCircle size={22} weight="duotone" aria-hidden="true" />
      <div>
        <strong>Unable to load this section</strong>
        <p>{message}</p>
      </div>
    </div>
  );
}

export function StressOverview({ snapshot, timeZone }: StressOverviewProps) {
  const predictionFailed = snapshot.failedSections.includes("latest-prediction");
  const prediction = snapshot.latestPrediction;
  const percentage = prediction ? getStressPercentage(prediction.probabilities) : null;
  const classCount = prediction?.probabilities?.length ?? 0;
  const classIndex = prediction?.class_index;
  const severity = percentage === null || classIndex === undefined ? "unknown"
    : classIndex >= classCount - 1 ? "high"
    : classIndex === 0 ? "low" : "moderate";

  return (
    <section aria-labelledby="latest-stress-heading" className={styles.overviewGrid}>
      <article className={styles.stressCard}>
        <div className={styles.cardHeadingRow}>
          <div>
            <p className={styles.cardEyebrow}>Latest synchronized result</p>
            <h2 id="latest-stress-heading" className={styles.cardTitle}>
              Current stress
            </h2>
          </div>
          <span className={styles.heroIcon} aria-hidden="true">
            <Pulse size={27} weight="duotone" />
          </span>
        </div>

        {predictionFailed ? (
          <SectionError message="Your latest prediction could not be retrieved. Try refreshing shortly." />
        ) : prediction ? (
          <>
            <div className={styles.stressResult} data-severity={severity}>
              <svg className={styles.stressArc} viewBox="0 -4 160 140" aria-hidden="true">
                <path d="M 25 121 A 72 72 0 1 1 135 121" />
                {percentage !== null && percentage > 0 && (
                  <path
                    d="M 25 121 A 72 72 0 1 1 135 121"
                    pathLength="100"
                    strokeDasharray={`${percentage} 100`}
                  />
                )}
              </svg>
              <div className={styles.stressReading}>
                <strong aria-label={percentage === null ? "Stress percentage unavailable" : undefined}>
                  {percentage === null ? "—" : `${percentage}%`}
                </strong>
                <span>{formatCurrentStressLabel(prediction.label)}</span>
              </div>
            </div>

            <dl className={styles.metaGrid}>
              <div>
                <dt>Recorded</dt>
                <dd>{formatDateTime(prediction.recorded_at, timeZone)}</dd>
              </div>
            </dl>
          </>
        ) : (
          <div className={styles.emptyCompact}>
            <strong>No stress readings yet</strong>
            <p>
              Complete a reading in the Android app and allow it to synchronize.
            </p>
          </div>
        )}
      </article>

      <div className={styles.vitalGrid} aria-label="Latest synchronized vitals">
        <VitalCard
          tone="heart"
          icon={<Heartbeat size={23} weight="duotone" />}
          label="Heart rate"
          value={prediction ? `${Math.round(prediction.heart_rate)} bpm` : "Not available"}
          detail="At the latest reading"
          unavailable={predictionFailed}
        />
        <VitalCard
          tone="steps"
          icon={<Footprints size={23} weight="duotone" />}
          label="Steps and activity"
          value={prediction ? prediction.daily_steps.toLocaleString("en-US") : "Not available"}
          detail={prediction ? "Synced from app" : "No synchronized reading"}
          unavailable={predictionFailed}
        />
        <VitalCard
          tone="sleep"
          icon={<MoonStars size={23} weight="duotone" />}
          label="Sleep"
          value={prediction ? `${prediction.sleep_hours.toFixed(1)} hr` : "Not available"}
          detail="Synced from app"
          unavailable={predictionFailed}
        />
      </div>
    </section>
  );
}

function formatCurrentStressLabel(label: string) {
  switch (label.toLowerCase()) {
    case "relaxed_low_stress": return "Relaxed";
    case "normal":
    case "not_stressed": return "Normal";
    case "stressed_high":
    case "stressed": return "High stress";
    default: return formatStressLabel(label);
  }
}

type VitalCardProps = {
  tone: "heart" | "steps" | "sleep";
  icon: React.ReactNode;
  label: string;
  value: string;
  detail: string;
  unavailable: boolean;
};

function VitalCard({
  tone,
  icon,
  label,
  value,
  detail,
  unavailable,
}: VitalCardProps) {
  return (
    <article className={`${styles.vitalCard} ${styles[`vital_${tone}`]}`}>
      <span className={styles.vitalIcon} aria-hidden="true">
        {icon}
      </span>
      <div>
        <p>{label}</p>
        <strong>{unavailable ? "Temporarily unavailable" : value}</strong>
        <small>{unavailable ? "Try refreshing shortly" : detail}</small>
      </div>
    </article>
  );
}
