import { describe, expect, it } from "vitest";
import { readFileSync } from "node:fs";

import { androidInviteIntentUrl } from "@/lib/sharing/invite-links";

describe("Android invitation link", () => {
  const token = "a".repeat(64);

  it("opens the installed app with the same invitation and keeps the web URL as fallback", () => {
    const intentUrl = androidInviteIntentUrl(token);
    expect(intentUrl).not.toBeNull();
    expect(intentUrl).toContain(`intent://stressguard-web.vercel.app/invite/${token}#Intent;scheme=https;package=app.stressguard.mobile;`);
    expect(intentUrl).toContain(`S.browser_fallback_url=${encodeURIComponent(`https://stressguard-web.vercel.app/invite/${token}`)};end`);
  });

  it("targets the Android application ID and a route accepted by its manifest", () => {
    const gradle = readFileSync("../app/build.gradle.kts", "utf8");
    const manifest = readFileSync("../app/src/main/AndroidManifest.xml", "utf8");
    const packageName = gradle.match(/applicationId\s*=\s*"([^"]+)"/)?.[1];
    expect(packageName).toBeTruthy();
    expect(androidInviteIntentUrl(token)).toContain(`;package=${packageName};`);
    expect(manifest).toContain('android:scheme="https" android:host="stressguard-web.vercel.app" android:pathPrefix="/invite/"');
  });

  it("does not put malformed or injected tokens in an app intent", () => {
    expect(androidInviteIntentUrl("not-a-token")).toBeNull();
    expect(androidInviteIntentUrl(`${token};package=another.app`)).toBeNull();
  });
});
