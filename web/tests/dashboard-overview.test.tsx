import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { DashboardOverview } from "@/components/dashboard/dashboard-overview";
import type { DashboardSnapshot } from "@/lib/dashboard/types";

afterEach(cleanup);

function emptySnapshot(overrides: Partial<DashboardSnapshot> = {}): DashboardSnapshot {
  return {
    profile: null,
    accountEmail: "test@example.com",
    latestPrediction: null,
    todaySummary: {
      readingCount: 0,
      stressedCount: 0,
      stressedProportion: null,
      latestRecordedAt: null,
    },
    recentAlerts: [],
    latestWorkout: null,
    freshness: "unavailable",
    failedSections: [],
    ...overrides,
  };
}

describe("DashboardOverview", () => {
  it("renders a safe fallback greeting and explicit empty states", () => {
    render(
      <DashboardOverview
        snapshot={emptySnapshot()}
        now={new Date("2026-10-02T12:00:00.000Z")}
        timeZone="UTC"
      />,
    );

    expect(screen.getByRole("heading", { name: "Good afternoon" })).toBeInTheDocument();
    expect(screen.getByText("No stress readings yet")).toBeInTheDocument();
    expect(screen.getByText("No readings today")).toBeInTheDocument();
    expect(screen.getByText("No alerts recorded")).toBeInTheDocument();
    expect(screen.getByText("No workouts synchronized")).toBeInTheDocument();
  });

  it("shows section-level failures without replacing healthy sections", () => {
    render(
      <DashboardOverview
        snapshot={emptySnapshot({
          todaySummary: null,
          failedSections: ["today-summary", "recent-alerts"],
        })}
        now={new Date("2026-10-02T12:00:00.000Z")}
        timeZone="UTC"
      />,
    );

    expect(screen.getByText("Summary unavailable")).toBeInTheDocument();
    expect(screen.getByText("Your alert history could not be retrieved.")).toBeInTheDocument();
    expect(screen.getByText("No workouts synchronized")).toBeInTheDocument();
  });

  it("shows the Android stress percentage while keeping readings and alerts separate", () => {
    render(
      <DashboardOverview
        snapshot={emptySnapshot({
          latestPrediction: {
            id: 1,
            user_id: "test-user",
            recorded_at: "2026-10-02T11:55:00.000Z",
            label: "not_stressed",
            class_index: 0,
            confidence: 0.65,
            probabilities: [0.65, 0.35],
            model_version: "test-model",
            heart_rate: 76,
            daily_steps: 2800,
            activity_level: 5100,
            sleep_hours: 7.1,
            out_of_training_range: false,
            created_at: "2026-10-02T11:56:00.000Z",
          },
          freshness: "fresh",
        })}
        now={new Date("2026-10-02T12:00:00.000Z")}
        timeZone="UTC"
      />,
    );

    expect(screen.getByRole("heading", { name: "Current stress" })).toBeInTheDocument();
    expect(screen.getByText("38%")).toBeInTheDocument();
    expect(screen.getByText("Normal")).toBeInTheDocument();
    expect(screen.getByText("No alerts recorded")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "View alert history" })).toHaveAttribute(
      "href",
      "/history?tab=alerts&records=alerts",
    );
  });
});
