const INVITE_ORIGIN = "https://stressguard-web.vercel.app";
// Must match applicationId in app/build.gradle.kts (not the Kotlin namespace).
const ANDROID_PACKAGE = "app.stressguard.mobile";

/** Opens the existing HTTPS invite route in the Android app when a browser supports intent links. */
export function androidInviteIntentUrl(token: string): string | null {
  if (!/^[0-9a-f]{64}$/.test(token)) return null;

  const inviteUrl = `${INVITE_ORIGIN}/invite/${token}`;
  return `intent://stressguard-web.vercel.app/invite/${token}#Intent;scheme=https;package=${ANDROID_PACKAGE};S.browser_fallback_url=${encodeURIComponent(inviteUrl)};end`;
}
