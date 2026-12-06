# StressGuard — Play submission packet

Prepared 6 December 2026 for Fahad Saleem. Privacy/support contact: **fahadsaleem1678@gmail.com**.

## 1. Release identity and delivery

- Phone: `app.stressguard.mobile`, versionName `1.0`, versionCode **1**, minSdk 26, compileSdk/targetSdk **36/36**.
- Watch: same applicationId and signing certificate, versionName `1.0`, versionCode **2**, minSdk 30, compileSdk/targetSdk **36/35**. Companion, not standalone. Separate version codes avoid collisions within one Play app.
- AGP **8.12.3**, wrapper **8.13**, Kotlin **2.0.21** retained. JDK 21 used for this build; do not use the machine's default JDK 26 with this Gradle version.
- Phone bundle: `app/build/outputs/bundle/release/app-release.aab`.
- Watch bundle: `wear/build/outputs/bundle/release/wear-release.aab`.
- Both release types disable debugging, enable R8 and resource shrinking, prohibit cleartext traffic, and disable Android cloud backup.
- Conservative keep rules cover app data models, generated Kotlin serializers, Supabase/Ktor, Room, WorkManager and ONNX JNI. No Retrofit, Firebase or explicit Gson integration exists in the application dependency declarations. Dependency consumer rules also participate.
- ONNX Android upgraded from 1.20.0 to 1.23.2 for native page alignment. Verify the actual bundled 64-bit ELF libraries with `tools/play-release/verify_bundle.py`; a dependency version alone is not proof of compatibility.
- Release signing uses ignored root `release-key.jks` and `keystore.properties`; RSA 2048, 10,000-day validity, alias `stressguard-upload`. Passwords are intentionally absent from this report. Securely back up both files outside Git. Do not regenerate the key for later updates.
- Enable Play App Signing. For companion communication, phone and watch must have the same Play app-signing identity. Register the **Play app-signing** SHA-1 with the Android OAuth client for this package, alongside the upload certificate if needed for local testing. Update the website's `/.well-known/assetlinks.json` with the new package and Play app-signing SHA-256 so invitation links verify.
- A friend's Console can hold this app only through the account owner's authorized access. The Console account owner remains responsible for its verified identity and declarations. Ensure the listing/privacy policy accurately distinguish Fahad Saleem's role from the publishing account where necessary. Nothing has been uploaded or published by this preparation.

Build and verification results are recorded in section 8 after execution.

## 2. Data Safety — answers and evidence

This covers **both Android artifacts** under the one package. The answers below reflect source code, not an audit of deployed Supabase/Groq/Google account settings or the separate web backend. Before Production, confirm provider contracts, actual deployments, retention settings and SDK disclosures. Internal-only testing is exempt from the Data Safety form; that exemption does not establish overall policy compliance.

### Top-level answers

- Does the app collect or share any required user data types? **Yes**.
- Is user data encrypted in transit? **Yes** for the Android application's HTTPS network endpoints and provider transport; release cleartext is disabled. Confirm backend-to-backend/provider behavior before attesting globally.
- Account creation: **Email address and password** and **Other methods: Google OAuth / Google sign-in**. Select the Console equivalents “Username and password” and “OAuth” if those are the offered labels.
- Account deletion URL: `https://stressguard-web.vercel.app/delete-account.html` **after deploying the supplied page**. In-app path: Settings → Request account deletion. This opens the public instructions; requests go to the privacy email and require manual fulfillment. Do not attest the process is operational until a full request has been rehearsed.
- Data deletion without account deletion: individual conversations can be deleted in-app. Other partial deletion requests can be handled through the privacy contact only when the operator has established that process; do not promise an automatic partial-deletion feature.
- Independent security review / certifications: **Do not claim one**; no evidence supplied.

### Data type entries

For every collected type below, answer **No** to “processed ephemerally”: Supabase stores records. The AI request may be transient upstream, but stored conversations mean the message category is not ephemeral overall. Associate these records with the signed-in user; do not describe them as anonymous.

1. **Personal info → Name**: collected, optional display name. Purpose: app functionality and account management. Shared: No, assuming Supabase is a contracted service provider acting on your behalf. Evidence: `ProfileRepository.kt`, Google metadata used to prefill the profile.
2. **Personal info → Email address**: collected, required for account access; optional recipient email for sharing invitations. Purposes: account management and app functionality. Shared: No under the processor and user-initiated-sharing exceptions. Supabase auth and invitation records store these addresses.
3. **Personal info → User IDs**: collected, required. Purposes: account management, app functionality, fraud prevention/security (authentication and ownership checks). Shared: No under the service-provider exception. Supabase UUIDs and sign-in identifiers/tokens link records.
4. **Personal info → Other info**: age, gender, occupation; collected, required for a completed monitoring profile. Purposes: app functionality/personalization. Shared: No under the service-provider exception. `ProfileRow`, `ProfileUpsert`, profile setup and stress feature construction are the evidence.
5. **Health and fitness → Health info**: collected. Includes BMI category, heart rate, sleep duration, stress estimates/confidence, health checklist conditions, alert feedback/severity and associated profile snapshots. Purposes: app functionality, personalization, and analytics (model evaluation/possible retraining of completed feedback). **Required** at category level because the monitoring profile requires BMI; sensor/checklist/feedback access is permission-based or voluntary. Document that distinction in reviewer notes. **Shared: Yes, conservatively**, because latest health context is sent to Groq during optional assistant use and its processor status/secondary use terms have not been verified. Mark purposes for sharing as app functionality/personalization. Invited-viewer disclosure is separately user initiated. Do not use a provider exception for Groq unless its contract and actual configuration support it.
6. **Health and fitness → Fitness info**: steps, activity level, workout timing and summaries; collected, optional through sensor grants/workout use. Purposes: app functionality and personalization. **Shared: Yes, conservatively**, because steps enter assistant context sent to Groq. Sharing purpose: app functionality/personalization. Health Connect sleep stages/oxygen are displayed locally; only sleep duration appears in prediction sync. Do not declare whole oxygen/stage records as uploaded without evidence.
7. **Messages → Other in-app messages**: collected, optional assistant conversations, including replies and recent history. Purpose: app functionality. **Shared: Yes, conservatively** for Groq inference; sharing purpose app functionality. These are not SMS or email message contents. Email addresses used for authentication are personal information, not collected email messages.
8. **App activity → App interactions**: collected; alert firing/dismissal, conversation session times and crisis-fallback flag, workout status and sharing access events. Core event logging is required when those features are used. Purposes: app functionality and analytics where used for evaluation. Shared: No under the service-provider exception; account-linked health aspects are also declared under Health info.
9. **App activity → Other user-generated content**: collected, optional invitation relationship labels and free text not already counted as messages. Purpose: app functionality. Shared: No under the service-provider/user-initiated disclosure exceptions. Avoid counting the same assistant text twice if Console guidance places all of it under Messages.
10. **App info and performance → Diagnostics**: collected, required once monitoring runs; preprocessing, inference, UI and alert timing, cold-start state, timestamps and model version. Purposes: analytics and app functionality. Shared: No under the Supabase service-provider exception. No dedicated crash-reporting SDK was found; do not select Crash logs just because local Logcat calls exist.

Do **not** select location, contacts, calendar, files/documents, photos, videos, audio, financial info, browsing history, installed app inventory or advertising ID based on this Android source. No advertising/tracking SDK or explicit persistent device identifier collection was found. Google/provider networking can process IP/request metadata; verify each provider's SDK disclosure and backend logs to determine whether Device or other IDs or additional categories must be added. Do not claim a globally exhaustive “no collection” finding from source inspection alone. Credentials and tokens are transmitted to authenticate; never disclose credentials in the store listing.

### Actual destinations and SDK inventory

- **Supabase Kotlin 3.1.4**: Auth, PostgREST, Edge Functions; **Ktor/OkHttp 3.1.2** HTTP transport; Kotlinx Serialization; account/session/profile, history and chat data.
- Synced tables: `profiles`, `stress_predictions`, `latency_metrics`, `alert_events`, `health_checklists`, `stress_feedback`, `workout_sessions`, `chat_sessions`, `chat_messages`; sharing invitation/access records and RPCs in `SharingRepository.kt`.
- **Groq**, server-side HTTP API at `api.groq.com`: `supabase/functions/chat/index.ts` sends message, last 12 turns and stress context. Despite stale Hugging Face comments, the current checked-in handler calls Groq. This file already had user changes before this task; it was inspected and preserved. Confirm deployed function matches it.
- **Google Play Services Wearable 18.1.0**: watch/phone vitals, commands, feedback and stress state via Data Layer. No direct BLE scanning permissions or raw Bluetooth SDK usage found.
- **Google Credential Manager 1.3.0 / Google ID 1.1.1**: optional Google authentication.
- **Health Connect 1.1.0-alpha07**: phone read-only sleep, oxygen saturation and steps.
- **Health Services 1.0.0-beta03**: watch heart-rate measurement and passive readings; Android SensorManager reads step counter.
- **ONNX Runtime Android 1.23.2**: local model inference; model assets remain bundled.
- **Room 2.6.1 / WorkManager 2.9.1**: private local database and background cloud sync; Android Keystore-backed token/profile preference encryption. Room health history is not separately encrypted by the app.
- UI/support: AndroidX Core, AppCompat, Activity, Lifecycle, ConstraintLayout, Fragment, Splashscreen, Compose/Wear Compose, Wear Tiles/ProtoLayout/complications, Material Components, Coroutines, MPAndroidChart. These are not evidence of advertising or analytics collection by themselves. See the Gradle dependency report and merged manifests for transitive libraries and permissions.

## 3. Health and permission declarations

Health apps declaration: **Yes, the app has health features**. Select the available categories corresponding to **stress management/mental wellness**, **activity and fitness**, and **sleep management**. Do not claim medical diagnosis, regulated medical-device status, clinical validation or emergency monitoring. No Health Connect writes, medical records, location, camera/microphone, SMS/call logs, storage or Accessibility access is requested.

Pasteable feature justification:

> StressGuard provides personal wellness trends using a compatible Wear OS watch and optional read-only Health Connect access. Heart rate and activity support on-device stress estimates. Sleep duration supports the estimate and sleep sessions/stages support the sleep screen. Optional oxygen saturation provides the sleep screen's average oxygen display. Steps support daily activity totals and reconciliation when a watch total is unavailable. Data is accessed with user permission. StressGuard is not a medical device and does not diagnose, treat, cure or prevent disease. Users should consult a qualified healthcare professional for medical concerns.

Phone declared permissions:

- `INTERNET`: account auth, sync, assistant and sharing.
- `ACCESS_NETWORK_STATE`: network-aware work.
- `VIBRATE`: stress-alert haptics.
- `POST_NOTIFICATIONS`: runtime grant on API 33+; alerts degrade when denied.
- `android.permission.health.READ_SLEEP`: read sleep duration/stages.
- `android.permission.health.READ_OXYGEN_SATURATION`: optional oxygen summary during sleep.
- `android.permission.health.READ_STEPS`: step aggregate reconciliation.

Watch declared permissions:

- `WAKE_LOCK`: device/work support.
- `VIBRATE`, `POST_NOTIFICATIONS`: haptics and optional notifications.
- `BODY_SENSORS`: heart rate. Target 35 retains this permission on newer platforms.
- `BODY_SENSORS_BACKGROUND`: optional passive background heart rate on API 33+; requested separately after the foreground grant. Background access is restricted and must be supported by the Play declaration/allowlisting as applicable. Do not claim it is approved yet.
- `ACTIVITY_RECOGNITION`: step counter.
- `RECEIVE_BOOT_COMPLETED`: restore passive registration after restart/update.

Libraries may merge additional permissions such as `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, WorkManager foreground support and the app's signature-only dynamic receiver permission. The final merged permission inventory is appended to section 8. A service's `android:permission` (e.g. passive-data binding, tile/complication binding) restricts callers and is not a requested user grant.

Phone Health Connect permission rationale now opens a dedicated offline policy screen. Android 14+ uses a permission-protected usage activity alias. No history-read extension or background Health Connect read permission is declared; unattended step reconciliation may be unavailable when the OS disallows it. Do not advertise unrestricted background Health Connect reads. Watch passive background monitoring is a separate feature.

Android 16 review: shared window insets handle system bars and IME, with bottom/cutout padding added for single-root screens. Predictive back uses AndroidX dispatchers; verify gesture back and keyboard behavior on devices. Large screens, landscape/cutouts, denied/revoked grants, Wear API 30/33/35/36, passive monitoring after reboot and release-minified ONNX/auth/sync must be exercised before Production. Unit tests and lint do not replace device validation.

## 4. Privacy policy and hosting

The complete ready-to-host policy is **[privacy-policy.html](privacy-policy.html)**. An identical copy is supplied at `web/public/privacy-policy.html` and bundled offline in `app/src/main/assets/privacy-policy.html`. The policy names Fahad Saleem and the confirmed email. It describes real data flows, AI processing, sharing, local storage limits, retention and deletion without claiming an unverified retention deadline or security certification.

Deploy the existing web project to expose:

- `https://stressguard-web.vercel.app/privacy-policy.html`
- `https://stressguard-web.vercel.app/delete-account.html`

These paths bypass Supabase session refresh in `web/proxy.ts`, so policy access does not depend on login or auth availability. This task supplies repository files; it does not publish the site. Verify both URLs return public HTML before copying them to Console. For GitHub Pages, copy the root HTML file and deletion page to the published directory, update absolute links to that host, and update the Android deletion URL before rebuilding.

Manual deletion runbook (required before claiming operational compliance): verify the requester controls the registered email; identify the immutable Supabase user UUID; revoke active sessions and sharing; delete associated account rows across the tables above and any deployed web report/storage data; delete the auth user via the secured administrator interface; confirm cascades and orphan cleanup; report completion and any actual backup/log retention exceptions. Never put a service-role credential in Android or public web code. Request a local storage clear on both devices and prevent signed-in devices from recreating deleted rows. A public email link alone does not demonstrate this backend process works.

Health Connect-derived data and feedback described as usable for retraining need a policy review of the specific training use and consent before actual retraining. The supplied policy discloses current code's intended use; it does not establish that all future training uses are permitted.

## 5. Ready-to-paste store listing

App name (11 characters):

**StressGuard**

Short description (76 characters):

**Track stress patterns, sleep and activity with your phone and Wear OS watch.**

Full description (under 4,000 characters):

StressGuard helps you reflect on everyday stress patterns alongside sleep and activity. Pair the Android phone app with a compatible Wear OS watch to bring your wellness information together.

FOLLOW YOUR PATTERNS
View on-device stress estimates based on your profile, heart rate, activity and sleep duration. Explore your history and trends, see when readings are stale, and receive alerts when the app detects sustained elevated estimates. Estimates can be inaccurate and may be affected by movement, sensor quality and information outside the model's training range.

SLEEP AND ACTIVITY
With your permission, read sleep sessions, steps and optional oxygen saturation from Health Connect. Review sleep details, set daily goals and record workout sessions with heart-rate and step summaries. Available data depends on your watch, supported sensors and connected health apps.

PHONE AND WATCH TOGETHER
Check your current state on your Wear OS watch, tile or supported complication. Grant optional background sensor access for passive monitoring. The watch companion requires the paired phone app for the complete experience.

REFLECT AND CONNECT
Use the optional AI assistant for general wellness guidance. Sending a message shares recent conversation history and available stress context with our AI service provider. AI replies may be inaccurate and are not medical advice. Choose whether to invite someone to view your shared dashboard, and revoke that access when you wish.

YOUR DATA AND CHOICES
Stress estimation runs on your phone. Account features synchronize health history, profile, checklist answers, completed alert feedback and workout summaries to your account. You control system permissions and sharing access. Read the privacy policy and request account deletion from Settings.

StressGuard is a wellness tool, not a medical device. It does not diagnose, treat, cure or prevent medical conditions and is not an emergency monitoring service. Consult a qualified healthcare professional for health concerns.

An account and internet connection are required for sign-in, cloud synchronization, sharing and the assistant. Local estimates can continue after setup when the needed profile and readings are available. Some features require a compatible Wear OS watch and Health Connect data.

Wear-specific description addition: “Companion app for StressGuard on Android. View watch readings, stress state, alerts, tiles and complications. Requires the paired StressGuard phone app. Heart-rate and activity permissions enable monitoring; optional background sensor access supports passive readings.”

## 6. App access and reviewer instructions

App access: **All or some functionality is restricted**. Authentication is required. Email/password and Google sign-in are implemented. No review bypass or fake credentials were added.

Create a dedicated, confirmed Supabase email/password account with synthetic profile and representative health history. Supply its real email and password privately in Play Console App access, not in Git or the public policy. Ensure it has no expiring OTP, MFA or regional restrictions. Test the exact minified release with those credentials. A real reusable reviewer account has **not** been provisioned by this task.

Paste after inserting actual credentials:

> Open StressGuard on the phone. Choose email/password sign-in and use the supplied review account. Complete any profile/checklist prompts with the synthetic account details. The dashboard, sleep, steps, trends, workout, assistant, sharing and Settings screens are available from the app navigation. A compatible paired Wear OS watch running the companion app and the same package/signing identity is required for live watch data. On the watch, grant heart-rate and activity access; background sensor and notification grants are optional and can be denied to test limited behavior. Health Connect requires a supported phone and seeded sleep/step/oxygen records. Missing sensor or Health Connect records show empty/waiting states. Settings contains the offline privacy policy and account deletion request. No debug menu is required.

Record a short demonstration showing permission requests, background monitoring disclosure, Health Connect rationale, key wellness screens and deletion-request access. Do not claim the synthetic history demonstrates clinical accuracy.

## 7. Console upload and remaining gates

1. Have the account owner create the Play app, invite authorized access, and confirm verified developer/contact details. The first upload fixes this package identity.
2. Enable Play App Signing. Create an Internal testing release for the phone bundle and enable the Wear OS form factor/track for the watch bundle. Select the correct artifacts; the watch bundle is separate, not embedded in the phone bundle.
3. Add tester emails/groups, save/publish the internal release, and share its opt-in URL. Test installation on both devices from Play. Register Play signing fingerprints for Google OAuth and invitation App Links.
4. Deploy the public policy/deletion pages; rehearse deletion and provider retention handling; provide genuine reviewer credentials.
5. Complete Data Safety, Health apps/Health Connect/sensor access declarations, content rating, target audience, ads declaration (No advertising SDK found), countries and pricing. Review the AI assistant's applicable generated-content reporting requirements and add any missing report/flag path before Production. No user-facing AI reporting path was found in this scan.
6. Supply required icons, screenshots, feature graphic and Wear screenshots. None were generated by this code preparation.
7. Run minified device smoke tests and Play pre-launch reports, including 16 KB devices. Confirm deployed Supabase schema/RLS/functions, Google OAuth and Groq processing configuration. Verify background sensor approval/allowlisting where required.
8. Production access depends on the publishing account's state. If the Console imposes a closed-testing requirement for that account, internal testing alone does not satisfy it. Follow the actual Production access checklist shown to the account owner.

Sources checked during preparation:

- [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-16)
- [Health Services permissions](https://developer.android.com/health-and-fitness/health-services/permissions)
- [16 KB page sizes](https://developer.android.com/guide/practices/page-sizes)
- [Play Data Safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Play account deletion requirements](https://support.google.com/googleplay/android-developer/answer/13327111)

## 8. Execution results

- `bundleRelease :app:testReleaseUnitTest :wear:testReleaseUnitTest :app:lintRelease :wear:lintRelease`: **BUILD SUCCESSFUL**.
- Phone: **232** release unit tests passed. Watch: **11** passed. No failures/errors/skips.
- Lint: **0 errors**; phone 148 warnings, watch 26 warnings and 1 hint. Warnings include dependency updates and UI/locale advice; they were not globally suppressed.
- Both AABs passed Google bundletool 1.18.3 structural validation. Both bundle configs specify `PAGE_ALIGNMENT_16K`.
- All bundled arm64-v8a/x86_64 ELF libraries passed 16 KB PT_LOAD alignment checks. Phone contains all three ONNX model assets.
- JDK `jarsigner -verify` verified signatures; both bundles have the same upload certificate. Self-signed/no-timestamp warnings are expected for this upload key. JDK also reports a JarInputStream entry-order warning for the AGP-generated ZIP; JarFile verification and bundletool structural validation pass.
- Upload certificate SHA-1: `C2:C4:3D:5D:A9:4B:BF:4E:BE:2A:86:47:BD:A9:B0:7E:2D:45:D9:E5`.
- Upload certificate SHA-256: `EC:6C:43:C2:1A:8C:87:BA:76:AA:94:63:A1:EE:CB:B0:8B:55:5C:5A:A8:26:F2:BB:61:1D:A3:A3:84:15:12:2E`.
- Website TypeScript check and ESLint of the changed proxy/landing component passed. HTML parsing and identical policy-copy checks passed. No live website deployment or browser/device smoke test was performed.
- Final merged manifests confirm package identity, version codes and target SDKs above; debugging is absent (Android default false), cleartext and backup are explicitly false.
- Phone merged permissions: `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `INTERNET`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `WAKE_LOCK`, `health.READ_OXYGEN_SATURATION`, `health.READ_SLEEP`, `health.READ_STEPS` (all prefixed `android.permission.`), plus `app.stressguard.mobile.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-only receiver protection).
- Watch merged permissions: `ACTIVITY_RECOGNITION`, `BODY_SENSORS`, `BODY_SENSORS_BACKGROUND`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `WAKE_LOCK` (all prefixed `android.permission.`), plus the same signature-only receiver permission.
- `FOREGROUND_SERVICE` is merged from library support; no health foreground service is declared by this application. Do not claim a new foreground health-service feature in Console.
- Root keystore and credentials are ignored by Git. Existing user edits in `.gitignore`, `supabase/functions/chat/index.ts` and testing files were preserved.
- Reproduce with JDK 21 and `gradlew.bat bundleRelease :app:testReleaseUnitTest :wear:testReleaseUnitTest :app:lintRelease :wear:lintRelease`. Validate structure with `java -jar bundletool.jar validate --bundle=<path>` and native libraries with `python tools/play-release/verify_bundle.py <phone.aab> <watch.aab>`.

The policy additionally covers the connected website's optional AWS Lambda/S3 report export found during the website review; this is not an Android AWS SDK integration. Confirm deployment-specific report lifecycle and deletion cleanup.

**Production is not yet cleared:** deploy policy/deletion pages, rehearse deletion, supply reviewer access/assets, confirm provider/deployed backend settings, complete applicable permissions and AI declarations/reporting, and finish minified-device/pre-launch validation. This packet is not Play approval or a completed upload.


### Final artifact checksums

- `app/build/outputs/bundle/release/app-release.aab`: 39,759,157 bytes; SHA-256 `de8f7acb2502370114bae5bdae6d28e0ac2ebc5d2dd583bd6b9245faaba0cc1b`.
- `wear/build/outputs/bundle/release/wear-release.aab`: 4,394,254 bytes; SHA-256 `c72c63169728c96821e5628f5990ea525644c22b7aca875af153b25176592f92`.

Final policy-asset refresh: `bundleRelease` succeeded; final phone bundle structure, signature and native alignment were rechecked. Full description is 2,301 characters; short description is 76 characters.
