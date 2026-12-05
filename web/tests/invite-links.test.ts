import { describe, expect, it } from "vitest";

import { androidInviteIntentUrl } from "@/lib/sharing/invite-links";

describe("Android invitation link", () => {
  const token = "a".repeat(64);

  it("opens the installed app with the same invitation and keeps the web URL as fallback", () => {
    const intentUrl = androidInviteIntentUrl(token);
    expect(intentUrl).not.toBeNull();
    expect(intentUrl).toContain(`intent://stressguard-web.vercel.app/invite/${token}#Intent;scheme=https;package=com.example.stressguard;`);
    expect(intentUrl).toContain(`S.browser_fallback_url=${encodeURIComponent(`https://stressguard-web.vercel.app/invite/${token}`)};end`);
  });

  it("does not put malformed or injected tokens in an app intent", () => {
    expect(androidInviteIntentUrl("not-a-token")).toBeNull();
    expect(androidInviteIntentUrl(`${token};package=another.app`)).toBeNull();
  });
});
