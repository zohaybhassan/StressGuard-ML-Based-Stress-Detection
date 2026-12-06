import { defineConfig } from "@playwright/test";
import path from "node:path";

import base from "./playwright.config";

const evidence = process.env.FYP_EVIDENCE_DIR ?? path.resolve("../.tmp/fyp-testing/browser");

// Public, signed-out tests use a non-existent backend and cannot write real records.
export default defineConfig({
  ...base,
  retries: 0,
  reporter: [
    ["list"],
    ["json", { outputFile: path.join(evidence, "playwright.json") }],
    ["html", { outputFolder: path.join(evidence, "html"), open: "never" }],
  ],
  outputDir: path.join(evidence, "artifacts"),
  use: {
    ...base.use,
    baseURL: "http://127.0.0.1:3100",
    storageState: { cookies: [], origins: [] },
    screenshot: "on",
    trace: "on",
  },
  webServer: {
    command: `"${process.execPath}" node_modules/next/dist/bin/next dev --hostname 127.0.0.1 --port 3100`,
    env: {
      NEXT_PUBLIC_SITE_URL: "http://127.0.0.1:3100",
      NEXT_PUBLIC_SUPABASE_URL: "https://stressguard-e2e.example.com",
      NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY: "sb_publishable_e2e_only",
      NEXT_TELEMETRY_DISABLED: "1",
    },
    url: "http://127.0.0.1:3100",
    reuseExistingServer: false,
    timeout: 120_000,
  },
});
