# Dashboard sharing

StressGuard owners can grant another account read-only access to synced stress history through the Android app or web portal. A recipient does not need a watch. The owner still needs the phone/watch pipeline to produce predictions.

## Setup

1. Apply `supabase/migrations/20261204000000_dashboard_sharing.sql` to the same Supabase project used by Android and web.
2. Configure the web portal's existing `NEXT_PUBLIC_SUPABASE_URL`, `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`, and `NEXT_PUBLIC_SITE_URL` values. Add the deployed web origin to Supabase Auth redirect URLs.
3. Deploy the web invite route and `web/public/.well-known/assetlinks.json` to `https://stressguard-web.vercel.app`. The file currently contains this development computer's Android debug certificate. Before distributing a release or Play build, add the release/Play app signing SHA-256 certificate fingerprint and confirm the final Android application ID. Check that `https://stressguard-web.vercel.app/.well-known/assetlinks.json` returns HTTP 200 with JSON and no redirect.
4. Android owners open **Settings → Share dashboard** to manage invitations natively. The Android app constructs invite links on the Vercel domain. The Android sharing and web sharing views use the same Supabase project and records.

## Owner and recipient flow

1. The owner opens **Sharing**, enters the recipient email, selects a descriptive relationship, and chooses seven or thirty days. The invitation link lasts 48 hours and is displayed once. On Android, **Share invite** opens the system share sheet for WhatsApp or another app; **Copy link** is available too.
2. The recipient opens the link, signs in with the invited, confirmed email address, reviews the data that will be visible, and accepts.
3. **Shared with me** then shows a read-only view of the owner's latest synced prediction and vitals, seven UTC days of stress proportions, and recent alerts. It identifies measurement and upload times; neither platform claims live sensing. Android viewers skip tracking profile and watch setup. They can enable their own tracking later.
4. The owner can revoke a grant or cancel a pending invitation. The recipient can leave a share. Access checks are repeated on every request and the database policies stop reads after revocation or expiry.

The relationship field labels an invitation; it does not verify that a recipient is a clinician. This first release does not support child accounts. The existing model profile is limited to adults aged 18–80.

## Data and permission boundary

Only `stress_predictions` and `alert_events` gain recipient SELECT policies, conditional on an active grant. There are no recipient INSERT, UPDATE, or DELETE policies. Profiles, health checklists, feedback, chat sessions, workouts, and account settings remain owner-only. A one-time random token is stored as a SHA-256 hash and is also bound to the recipient's confirmed email. The owner and recipient each use their own Supabase account; credentials are never shared.

## Two-account acceptance check

1. Sign in as owner A and create a family invitation for recipient B. Check that the link opens the invitation after B signs in and that B can see A's synced readings.
2. Open the same link as unrelated account C. It must reveal neither A's identity nor data, and acceptance must fail.
3. As B, try changing a row or reading A's profile, chat, or checklist through the Supabase API. All must be denied by RLS.
4. As A, revoke B's grant. Refresh B's shared page and query the two shared tables again; both must deny access immediately. Repeat with an expired grant and a cancelled or expired invitation.
5. Disconnect A's phone and verify B sees old measurement/upload times rather than a live status.

The migration and these live account checks are required before calling the feature deployed.

## Android deep-link testing

1. Build and install the debug APK without clearing app data. The existing owner account should still open its personal dashboard. **Settings → Share dashboard** should open the native screen.
2. Before the Vercel update is live, test routing directly with `adb shell am start -a android.intent.action.VIEW -d "https://stressguard-web.vercel.app/invite/<64 lowercase hex characters>" com.example.stressguard`. A fabricated token should reach the native invitation screen and show **Invitation unavailable** after sign-in; it should never reveal owner data.
3. After deploying the web changes, create a real invitation for account B on the phone. Choose WhatsApp in the system share sheet and send it to B. Opening the link on B's Android phone should launch StressGuard, preserve the invitation through sign-in or registration, and show the native invitation preview. An uninstalled phone should open the web route.
   If WhatsApp opens its in-app browser instead, the web invitation offers **Open in StressGuard app** and **Continue on web**. The app button targets the existing Android invite route; if the app is unavailable, the browser stays on the same web invitation.
4. Sign in as B using the exact confirmed invited email, accept, and verify **Shared with me** works with no watch or tracking profile. Check the latest measurement and upload times, seven-day history, alerts, and empty states.
5. Revoke the access from A and refresh on B. The shared view must become unavailable. Repeat with the wrong signed-in email, an expired or cancelled invite, and account sign-out/sign-in.

If an ordinary tapped link opens the browser instead of the app, check the domain association using `adb shell pm get-app-links com.example.stressguard`. The debug fingerprint in `assetlinks.json` matches this development computer only; APKs signed elsewhere need their own fingerprint added.
