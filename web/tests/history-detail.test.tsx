import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { HistoryDetailDialog } from "@/components/history/history-detail-dialog";
import { HistoryTable } from "@/components/history/history-table";
import type { PredictionHistoryItem } from "@/lib/history/types";

const router = vi.hoisted(() => ({ replace: vi.fn() }));
vi.mock("next/navigation", () => ({
  useRouter: () => router,
  usePathname: () => "/history",
  useSearchParams: () => new URLSearchParams("tab=predictions&detail=prediction%3A1"),
}));

afterEach(cleanup);

const prediction: PredictionHistoryItem = {
  kind: "prediction", id: 1, occurredAt: "2026-10-02T00:10:00.000Z",
  label: "not_stressed", stressPercentage: 38, heartRate: 76,
  sleepHours: 7.1, activityLevel: 8000, dailySteps: 0, outOfTrainingRange: false,
};

describe("History detail dialog", () => {
  it("shows an accessible prediction detail and removes its URL state on close", () => {
    render(<HistoryDetailDialog timeZone="UTC" item={prediction} />);
    const heading = screen.getByRole("heading", { name: "Prediction" });
    expect(heading).toBeVisible();
    expect(within(heading.closest("header")!).getByText("Within training range")).toBeVisible();
    expect(screen.getByText("38%")).toBeVisible();
    expect(screen.queryByText("Confidence")).not.toBeInTheDocument();
    expect(screen.queryByText("Model version")).not.toBeInTheDocument();
    expect(screen.getByText("Steps since midnight").nextElementSibling).toHaveTextContent(/^0$/);
    expect(screen.getByText("Model step input").nextElementSibling).toHaveTextContent("8,000");
    fireEvent.click(screen.getByRole("button", { name: "Close history detail" }));
    expect(router.replace).toHaveBeenCalledWith("/history?tab=predictions", { scroll: false });
  });
});

describe("Prediction history table", () => {
  it("uses stress percentage in place of context and handles readings without a score", () => {
    render(<HistoryTable tab="predictions" timeZone="UTC" items={[
      prediction,
      { ...prediction, id: 2, stressPercentage: null },
    ]} />);
    const table = within(screen.getByRole("table"));
    expect(table.getByRole("columnheader", { name: "Stress percentage" })).toBeInTheDocument();
    expect(table.queryByRole("columnheader", { name: "Context" })).not.toBeInTheDocument();
    expect(table.getByRole("cell", { name: "38%" })).toBeInTheDocument();
    expect(table.getByRole("cell", { name: "Not available" })).toBeInTheDocument();
  });
});
