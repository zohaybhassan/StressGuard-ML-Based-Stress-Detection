"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";

const REFRESH_INTERVAL_MS = 60_000;

export function DashboardRefresh() {
  const router = useRouter();

  useEffect(() => {
    const refreshVisibleDashboard = () => {
      if (document.visibilityState === "visible") router.refresh();
    };

    const timer = window.setInterval(refreshVisibleDashboard, REFRESH_INTERVAL_MS);
    document.addEventListener("visibilitychange", refreshVisibleDashboard);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", refreshVisibleDashboard);
    };
  }, [router]);

  return null;
}
