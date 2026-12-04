# StressGuard FYP-II Viva and Defense Questions

This handbook is based on the implementation currently present in the StressGuard repository. It is intended for viva preparation, not as a script that must be memorized word for word.

> **Most important defense rule:** explain what the system actually does, then state the trade-off or limitation honestly. Do not defend an inaccurate claim merely because it appears in an old slide or plan.

## How to use this document

1. Learn the **one-minute system explanation** first.
2. Memorize the **verified numbers and facts**.
3. Practice answering each question in your own words.
4. For the penetration-testing section, insert the exact tools and findings from the external tester's report. Do not invent them.
5. If the code changes, update this document before the final defense.

---

## One-minute explanation of the complete system

StressGuard is an offline-first stress-awareness system consisting of a Wear OS application, an Android phone application, a Supabase backend, and a Next.js web dashboard. The watch collects heart rate and daily steps through Wear OS Health Services and sends encrypted readings to the phone through the Wearable Data Layer `MessageClient`. The phone combines those readings with sleep data from Health Connect and profile information, builds the model's 22-feature vector, and runs three ONNX models locally: Random Forest, XGBoost, and CatBoost. Their probability vectors are averaged using equal-weight soft voting.

The prediction is stored first in the phone's Room database. A sustained high-stress rule—three high predictions among the latest five—can generate phone and watch notifications. WorkManager later uploads eligible records to Supabase when a network is available. The web dashboard reads the synchronized records for history, trends, and report generation. The AI assistant is separate from prediction: a Supabase Edge Function protects the Hugging Face token, performs deterministic crisis checks, and then calls Llama 3.1 8B Instruct for supportive conversation. Stress detection remains on-device and continues without the network.

---

## Verified facts to memorize

| Topic | Verified fact |
|---|---|
| Shipped prediction task | Binary: `not_stressed` and `stressed` |
| Original binary threshold | Stress level 7 or above is `stressed` |
| Shipped ensemble | Random Forest + XGBoost + CatBoost |
| Ensemble method | Equal-weight soft voting over probability vectors |
| Features | 22 |
| Continuous features | Age, heart rate, daily activity level, sleep duration |
| Other features | Gender, occupation one-hot columns, and BMI category columns |
| Mobile format | Three ONNX files plus a JSON manifest |
| Runtime | ONNX Runtime Android 1.20.0 |
| Approximate model bundle size | 13.8 MB |
| Shipped ONNX holdout accuracy | 0.8877, approximately 88.77% |
| Shipped ONNX weighted F1 | 0.8878 |
| High-stress recall | Approximately 0.8624 in the documented shipped evaluation |
| Android parity result | Maximum probability difference about `2.3 × 10^-7`; zero class disagreements |
| Watch-to-phone transport | Google Play Services Wearable `MessageClient`, not raw BLE/GATT |
| Watch message path | `/stress_vitals` |
| Phone-to-watch state path | `/stress_state` |
| Watch sampling | Foreground `MeasureClient`; background `PassiveMonitoringClient` |
| Transmission floor | One transmission at most every 5 seconds |
| Stale-reading threshold | 30 seconds for the live display |
| Alert smoothing | 3 high predictions among the last 5 |
| Alert cooldown | 10 minutes |
| Local database | Room/SQLite |
| Background synchronization | WorkManager, connected network, approximately every 30 minutes |
| Cloud platform | Supabase Auth, Postgres, Row Level Security, Edge Functions |
| Assistant model | `meta-llama/Llama-3.1-8B-Instruct` |
| Assistant host | Hugging Face router, called only from a Supabase Edge Function |
| Assistant history sent per request | Last 12 turns |
| Assistant output ceiling | 300 tokens |
| Assistant timeout | 25 seconds |
| Web stack | Next.js, React, TypeScript, Supabase SSR, Recharts |
| Phone minimum SDK | 26 |
| Watch minimum SDK | 30 |
| Compile/target SDK | 36 |

### Metric wording to use carefully

The manifest contains metrics from different stages of export/refitting. For the shipped raw-unit ONNX bundle, quote **approximately 88.77% holdout accuracy and 88.78% weighted F1**. Do not combine that number with the older z-scored bundle's approximately 89.4% figure.

---

# 1. System Architecture and Scope

### Q1. What problem does StressGuard solve?

StressGuard helps users become aware of possible stress patterns by combining wearable heart rate, activity, sleep, and profile information. It presents a simple stress estimate, trends, sustained-stress alerts, and supportive actions. It is a wellness-awareness prototype, not a diagnostic medical device.

### Q2. What are the major system components?

There are four main surfaces: the Wear OS watch app, the Android phone app, the Supabase backend, and the Next.js web dashboard. The ML training scripts form a fifth development-time component, but they do not run in production.

### Q3. Where is the actual stress prediction performed?

Prediction is performed locally on the Android phone using ONNX Runtime. The sensor-to-feature-to-inference-to-alert path does not require Supabase or Hugging Face.

### Q4. Why was inference placed on the phone rather than in the cloud?

Local inference reduces latency, avoids dependence on connectivity, keeps the alert path operational in airplane mode, and avoids sending every sensor reading to a server. The phone also has more processing and battery capacity than the watch, making it a better place for a 13.8 MB ensemble.

### Q5. Why not run the models directly on the watch?

Running three ONNX models on the watch would increase memory pressure, loading time, battery use, and implementation complexity. The watch is optimized for sensing and glanceable interaction; the phone is better suited to inference, persistence, synchronization, and richer UI.

### Q6. Is the backend the source of truth for live stress detection?

No. Room is the local source of truth for the real-time pipeline, while Supabase is used for durable cross-device history, authentication, assistant sessions, and the web experience. Cloud synchronization is deliberately outside the alert path.

### Q7. What happens if the internet is unavailable?

Watch sensing, phone inference, local history, trends based on local data, Workout Mode, and stress alerts can continue. Supabase synchronization waits for connectivity. The AI assistant cannot provide generated conversation, but it has deterministic local crisis handling and a breathing fallback.

### Q8. Is StressGuard a medical device?

No. It is an academic wellness-awareness prototype. It does not diagnose anxiety, depression, or any disease, and it does not prescribe treatment. UI and notification wording intentionally avoid diagnostic claims.

### Q9. What is the strongest architectural claim of the project?

The strongest claim is that live detection and alerting are local and network-independent. The backend improves durability and access, but it is not a dependency for generating a prediction or alert.

### Q10. Why use separate phone and watch modules?

They have different APIs, lifecycles, permissions, UI constraints, and power budgets. A dedicated Wear OS module can use Health Services, tiles, complications, and watch notifications, while the phone module can use Health Connect, Room, ONNX Runtime, WorkManager, and full-size dashboards.

---

# 2. Dataset, Preprocessing, and Feature Engineering

### Q11. Which dataset was used?

The ML engine uses the Sleep Health and Lifestyle dataset stored as `ml_engine/data/sleep_health_dataset.csv`. A crucial limitation is that each row represents a person or lifestyle profile, not a moment-by-moment wearable observation.

### Q12. How many features does the deployed model receive?

It receives 22 features. Four are continuous—age, heart rate, daily activity level, and sleep duration—and the rest represent gender, occupation, and BMI through encoded categorical columns.

### Q13. Why are there 22 features when the watch only measures two values?

The watch supplies heart rate and steps. Sleep comes from Health Connect, while age, gender, occupation, and BMI come from profile setup. The feature builder combines these sources in the exact order declared by the model manifest.

### Q14. How were categorical variables represented?

They were one-hot encoded with `drop_first=True`. Therefore Female, Accountant, and Normal BMI act as the implicit all-zero reference categories rather than having their own columns.

### Q15. Why was class balancing required?

An imbalanced dataset can make accuracy look good while the minority stress class is detected poorly. Balancing was used to give the model more representative exposure to the classes during training.

### Q16. Why use SMOTENC instead of ordinary SMOTE?

The dataset contains both continuous and categorical values. Ordinary SMOTE interpolated one-hot columns and produced impossible profiles, such as fractional or multiple occupations. SMOTENC handles continuous and nominal variables differently and preserves valid categories.

### Q17. What defect was found in the earlier oversampling pipeline?

The earlier process produced 504 impossible rows out of 2,360—about 21.4%—after interpolating and rounding one-hot columns. The corrected preparation script uses SMOTENC and asserts that impossible category combinations are zero.

### Q18. Why standardize values inside SMOTENC if the deployed model uses raw units?

Standardization is used only for the neighbor-distance calculation during resampling. Without it, daily steps would dominate sleep because their numerical ranges differ greatly. The transformation is inverted after resampling, and the exported model is trained and invoked using raw physical units.

### Q19. Why did the app previously return almost constant predictions?

An earlier model expected standardized inputs while the app supplied raw values. For example, a heart rate such as 92 was far outside the tree thresholds learned from z-scores. Tree models then repeatedly reached the same outer leaves and produced confident but almost constant results.

### Q20. How was the input-scale problem fixed?

The models were retrained on raw physical units, the manifest records `input_units: raw_physical`, and the app supplies years, bpm, steps, and hours directly. `diagnose_input_scale.py` and Python-to-Android parity tests verify that training and mobile inference agree.

### Q21. What are the important training ranges?

The documented ranges are approximately 43–109 bpm for heart rate, 1,000–16,036 for activity, 5.1–10 hours for sleep, and 18–80 years for age. Plausible live values outside these ranges are not discarded; they are flagged as extrapolation.

### Q22. Why not reject every value outside the training range?

A live value can be physiologically plausible but absent from the training dataset—for example, heart rate above 109 during exercise. Rejecting it would lose real data. The app instead distinguishes impossible inputs from plausible extrapolation and communicates reduced reliability.

### Q23. What inputs are rejected as invalid?

The current validation rejects heart rates outside 30–220 bpm and negative step counts. These represent values that should not be given to the model as meaningful human readings.

### Q24. Why is “daily steps” a difficult feature?

In the training dataset, Daily Steps represents a person's typical complete-day activity. On the watch, `STEPS_DAILY` means steps accumulated since midnight. Feeding an early-morning count directly gives the model the correct number for the wrong concept.

### Q25. How was the daily-steps mismatch mitigated?

`StepHistory` resolves the activity input using the maximum of today's available values and the most recent complete-day total. Watch-owned counts take priority over Health Connect fallback data. On the first day, the partial value is used honestly and the result remains flagged when outside the training range.

### Q26. Why not simply use yesterday's steps all day?

That would ignore genuine activity changes today. The resolver lets today's count take over as it grows while using a recent complete day to avoid treating every early morning as extremely inactive.

### Q27. What limitation remains in the dataset?

Occupation acts as a strong proxy for the stress label. Feature-influence analysis found a larger probability swing from occupation than from all live vitals, and some occupations remain in one predicted class across the full vital range. This limits physiological validity.

### Q28. Why was occupation not removed?

Removing it would create a different model and invalidate comparison with earlier iterations and reported results. The project retained it for continuity but measured and disclosed the limitation. A production model should use independently observed physiological and stress data.

### Q29. Is the reported accuracy completely unbiased?

No. SMOTENC was applied before the train/test split in the inherited pipeline, so synthetic information may leak across the boundary and make the result optimistic. This is explicitly documented. A stronger future pipeline would split first and resample only the training fold.

### Q30. Why is disclosing a model limitation important?

An examiner can distinguish a measured limitation from an unnoticed defect. Disclosing it prevents the application from making medical claims and shows that the team understands data quality, leakage, extrapolation, and model bias.

---

# 3. Model Selection, Comparison, and Evaluation

### Q31. Which models were investigated?

The tuning work considered Random Forest, XGBoost, CatBoost, LightGBM, and SVM, followed by voting and stacking ensembles over strong candidates. Earlier baseline work also included Logistic Regression and a stacking approach with an MLP meta-learner.

### Q32. Which models are actually shipped in the Android app?

The deployed ensemble contains Random Forest, XGBoost, and CatBoost. Each is exported as a separate ONNX graph.

### Q33. Why use tree-based models for this problem?

The dataset is tabular, mixes continuous and encoded categorical features, and contains nonlinear interactions. Tree ensembles handle these characteristics well, require less preprocessing than many distance- or gradient-based methods, and provide strong performance on modest tabular datasets.

### Q34. Why combine three models instead of using only the best individual model?

The models have different learning mechanisms and error patterns. Averaging their probability outputs reduces dependence on a single learner and produced stronger holdout performance than the individual exported members.

### Q35. What is soft voting?

Each model returns a probability vector. The vectors are averaged element by element, and the class with the largest average probability is selected. Equal weights are used in the deployed bundle.

### Q36. Why use soft voting rather than hard voting?

Hard voting uses only each model's final label and discards confidence. Soft voting preserves the full probability distribution, supports the dashboard score, and distinguishes a weak agreement from a strong one.

### Q37. Why are the ensemble weights equal?

Equal weights are simple, reproducible, and avoid adding another optimization layer that could overfit a limited dataset. The three exported learners performed in a similar range, so there was not enough evidence to justify a more complex weighting scheme.

### Q38. A stacking model scored slightly higher on the PC. Why was it not shipped?

The best desktop tuning candidate reached roughly 89.6% accuracy, while the shipped raw-unit ONNX soft-voting bundle reached roughly 88.77%. The deployment decision also considered reliable ONNX conversion, mobile compatibility, predictable inference, and verifiable parity. The selected RF/XGBoost/CatBoost bundle could be exported and reproduced consistently on Android; the small metric gain did not justify a less reliable deployment path.

### Q39. Why use a binary model instead of three stress levels?

Both were evaluated. The binary bundle achieved approximately 88.77% accuracy and 88.78% weighted F1, while the documented three-level bundle was around 77.97% accuracy and 78.00% weighted F1. The binary model was therefore the more reliable MVP.

### Q40. How is the binary label constructed?

The original stress scale is thresholded at 7. Values from 1–6 map to `not_stressed`, while 7–10 map to `stressed`.

### Q41. Why report F1 as well as accuracy?

Accuracy alone can hide unequal class performance. Weighted F1 considers both precision and recall across classes and is more informative when class balance or error costs matter.

### Q42. Why is high-stress recall important?

Recall measures how many truly stressed samples are detected. In this domain, a false negative can be more consequential than a false positive because it misses an opportunity to support the user. However, excessive false positives would also cause alarm fatigue, so recall must be considered with precision.

### Q43. What does the confusion matrix show for the shipped app manifest?

The manifest records 257 true not-stressed, 26 false stressed, 28 missed stressed, and 161 correctly detected stressed samples for one reported evaluation stage. The app also records refit/ONNX metrics, which is why the manifest contains more than one metric block.

### Q44. Why is there more than one accuracy value in the manifest?

Model conversion required refitting some estimators on float32 NumPy input while preserving feature order. The manifest records the earlier reported ensemble metrics and the refit/ONNX bundle metrics separately. For the deployed graph, the ONNX bundle's approximately 88.77% figure is the defensible number.

### Q45. How were hyperparameters selected?

`RandomizedSearchCV` was used rather than exhaustively trying every combination. The raw-unit binary tuning run used 20 randomized iterations per model, which provides broader exploration at a manageable computational cost.

### Q46. Why use randomized search instead of grid search?

Grid search spends computation on every combination, including dimensions that may have little effect. Randomized search can explore a wider parameter space under the same budget and is appropriate when several models have many hyperparameters.

### Q47. What proves that the model running on Android is the evaluated model?

The exporter writes a manifest and fixed parity samples. `StressInferenceParityTest` runs those samples through the Android ONNX bundle and compares probabilities with Python output. The documented maximum difference is around `2.3 × 10^-7`, with zero label disagreements.

### Q48. Why is tiny probability difference acceptable?

The difference is consistent with float32 numerical rounding between runtimes, not a behavioral mismatch. The class outputs remained identical.

---

# 4. ONNX Export and Android Inference

### Q49. Why was ONNX selected?

ONNX provides a common deployment representation for the three different tree libraries. ONNX Runtime Android can execute all three models through one mobile runtime, avoiding Python or separate native inference libraries for each model.

### Q50. Why not TensorFlow Lite?

The selected models originate from scikit-learn, XGBoost, and CatBoost rather than TensorFlow. ONNX has direct conversion paths for these estimators and allowed the team to preserve the trained ensemble with less reimplementation risk.

### Q51. What files are packaged in the Android app?

The app assets contain `random_forest.onnx`, `xgboost.onnx`, `catboost.onnx`, and `stressguard_mobile_manifest.json`.

### Q52. Why is a JSON manifest required?

It defines feature order, labels, class count, input units, ONNX filenames, and model-specific input/output tensor names. This avoids duplicating an invisible contract in Kotlin and lets the app fail loudly if a new export is incompatible.

### Q53. Why is feature order so important?

The model receives an array, not named columns. If age is placed where heart rate is expected, inference may still succeed technically while producing confident nonsense. Reading the order from the manifest prevents silent column misalignment.

### Q54. How is the model loaded efficiently?

The three ONNX sessions are initialized lazily and retained for the process lifetime. Reloading roughly 13.8 MB of graphs for every reading would dominate latency and waste battery.

### Q55. How are predictions calculated on Android?

The app builds a float32 tensor in manifest order, runs all three sessions, extracts each probability vector, averages the vectors element-wise, and takes the argmax class.

### Q56. Is the displayed stress percentage the same as `P(stressed) × 100`?

No. `StressDisplay.score` maps class probabilities onto presentation anchors from 10 to 90. For the binary model, it is effectively `10 + 80 × P(stressed)`. It is a normalized UI stress score, not a clinical probability or the original 1–10 label.

### Q57. Why not display raw model confidence directly?

Raw confidence answers how certain the classifier is about a class, not how severe stress is. The anchored score creates a consistent gauge across supported class bundles, but it must be described as a display score rather than a medical percentage.

### Q58. What happens when an input is outside the training range?

The model still runs if the value is physiologically plausible, but the prediction is stored and displayed with an out-of-training-range flag. This is important because tree models clamp rather than extrapolate smoothly.

### Q59. Why is cold-start latency separated from steady-state latency?

The first inference loads all model graphs and is much slower. Mixing that with warmed inference produces an average that describes neither experience. The project stores a `coldStart` flag and reports the two separately.

### Q60. What latency was measured?

On the documented physical phone run, receive-to-prediction averaged about 45.4 ms over 94 steady-state readings, with a 7–193 ms range. Five cold starts averaged about 1,337 ms.

### Q61. Does that latency include the watch-to-phone transmission?

No. It starts when the phone receives the message. Measuring end-to-end transport accurately would require synchronized device clocks or a round-trip protocol. The honest claim is phone-arrival-to-prediction latency.

---

# 5. Wear OS Sensing and Phone–Watch Communication

### Q62. Which watch APIs collect health data?

The watch uses `MeasureClient` while its activity is visible and `PassiveMonitoringClient` for background collection through `PassiveVitalsService`.

### Q63. Why use both foreground and passive APIs?

Foreground measurement provides responsive live UI while the app is open. Passive monitoring continues through Health Services when the screen turns off or the process is killed, but it delivers samples in batches to save power.

### Q64. Why was `MeasureClient` alone insufficient?

It stops when the activity is no longer in the foreground. A stress-monitoring system that only measures while the user stares at the watch would miss most of the day.

### Q65. What values are requested from Health Services?

The passive configuration requests heart rate in bpm and daily steps. Sleep is not obtained from watch Health Services in this project.

### Q66. How frequently does background data arrive?

Health Services may collect frequently but deliver batches roughly minutes apart. The documented device run observed batches around every 1.5–5.5 minutes. The app forwards the newest appropriate sample rather than every element of a large batch.

### Q67. Does the project communicate through raw BLE?

No. It uses Google Play Services Wearable Data Layer `MessageClient`. Google Play Services chooses the underlying available route, such as Bluetooth or Wi-Fi. The application does not implement a custom BLE GATT server for the current transport.

### Q68. Why choose `MessageClient`?

It is designed for short, immediate messages between paired Wear OS and Android nodes and integrates with `WearableListenerService`, allowing delivery even when the phone UI is closed. It also avoids managing BLE discovery, GATT characteristics, reconnection, and transport selection manually.

### Q69. What is the watch payload format?

Before encryption, it is a compact string containing heart rate, daily steps, and sample age in milliseconds, separated by delimiters. It is sent on `/stress_vitals`.

### Q70. Why send sample age rather than a timestamp?

The watch and phone clocks may not be perfectly synchronized. An elapsed age remains meaningful on either device, allowing the phone to reconstruct when the measurement occurred without trusting matching wall clocks.

### Q71. Why does only a fresh heart-rate event trigger transmission?

Step updates are frequent and can resend the same old heart rate. Earlier behavior turned one HR measurement into several predictions and polluted the smoothing window, latency records, and history. Steps now ride with the next fresh heart-rate reading.

### Q72. Why impose a five-second minimum send interval?

Every message causes phone parsing, feature construction, three-model inference, database storage, alert evaluation, and state publishing. The interval prevents duplicate foreground/passive events from causing unnecessary CPU, radio, and database work.

### Q73. How are steps kept correct when multiple sources update them?

The watch store keeps the maximum within the same day, preventing a weaker foreground baseline from overwriting a stronger passive daily count. It resets at the day boundary.

### Q74. Why did your friend's watch show live HR and steps but stale stress?

HR and steps are produced locally on the watch, while stress is computed on the phone and returned through `/stress_state`. Live vitals with stale stress therefore indicate a failure or version mismatch in the phone-to-watch return path, often an old watch APK, signature mismatch, pairing/node issue, or incompatible protocol.

### Q75. How does the watch receive the stress result?

After inference, `WatchStatePublisher` sends the phone's canonical display state to the originating watch node. `WatchStateListenerService` decrypts and stores it, and the watch UI, tile, and complication read that shared state.

### Q76. Why should the phone send the final displayed score instead of making the watch calculate it?

It creates one source of truth. If phone and watch independently convert probabilities into a score, they can display different values for the same prediction.

### Q77. How is staleness handled?

The state includes measurement time/age information. The UI updates its age even when no new message arrives and labels sufficiently old readings rather than presenting cached data as live.

### Q78. What happens after a watch reboot or app update?

Passive monitoring registration is re-established on app start, boot completion, and package replacement because registrations may not survive those events reliably.

### Q79. Why are Wear OS health permissions complicated?

Permission names and controllers changed in newer Android/Wear OS versions. API 35+ uses health-specific permissions, and background access depends on the corresponding foreground grant. Platform permission output may also disagree with Health Services' own authorization state.

---

# 6. Prediction Pipeline, Storage, and Concurrency

### Q80. Describe the end-to-end prediction pipeline.

`VitalReceiverService` receives, decrypts, parses, and validates a watch message. `StressPipeline` resolves the activity feature, reads cached sleep, builds the 22-feature vector, runs the three ONNX models, stores the prediction in Room, evaluates alerts, records latency, publishes watch state, and lets the dashboard observe stored/live state.

### Q81. Why is the pipeline process-scoped rather than Activity-scoped?

Most passive readings arrive when no screen is open. Activity-scoped logic would discard them and reset both the alert smoothing window and model sessions whenever the UI closed.

### Q82. Why use a mutex?

Messages and debug operations can enter from different background threads. The mutex serializes access to shared model and smoothing state, preventing overlapping inference or inconsistent windows.

### Q83. Why does the listener block while processing a message?

`WearableListenerService.onMessageReceived` already runs away from the main UI thread. If it launched unowned asynchronous work and returned, the service could be destroyed before inference finished. The implementation blocks the service callback until that pass is safely complete.

### Q84. Why use Room?

Room provides structured, queryable, transaction-safe local storage with compile-time DAO checks and migrations. It keeps the core system operational offline and supports trends, alert cooldown, feedback, and eventual cloud synchronization.

### Q85. What information is stored for each prediction?

The row includes label, class index, confidence, full probabilities, model version, heart rate, raw steps, resolved activity level, sleep hours, timestamp, and extrapolation status. Storing raw and resolved activity allows later explanation of what the watch observed versus what the model actually received.

### Q86. Why store the full probability vector?

An argmax label loses uncertainty information. Full probabilities support later analysis, display conversion, model comparison, feedback auditing, and reproducibility.

### Q87. How is local retention handled?

Rows older than 30 days are removed only after they have been synchronized. This avoids silently deleting the only copy of data accumulated during a long offline period.

### Q88. Why are database migrations tested?

Users may update from older versions with existing history. Schema validation alone can pass even if a migration drops and recreates a table. The migration tests also verify that real rows survive.

### Q89. Why does logout clear local history?

The local tables are not keyed by user. Keeping them after logout could show one person's wellness data to the next account on the same phone. The system therefore clears local state and restores the authenticated user's recent cloud history after login.

### Q90. How is history restored after login?

The repository downloads approximately the latest 14 days from Supabase in pages, converts rows into already-synced Room entities, and merges them by recorded timestamp. It does not overwrite fresh offline rows or put restored data back into the upload queue.

---

# 7. Alerts, Feedback, and Workout Mode

### Q91. What causes a high-stress alert?

The policy fires when at least three of the last five predictions are the highest-stress class, provided the cooldown has expired and the user has not muted alerts.

### Q92. Why use three of five rather than one high prediction?

A single high reading can result from stairs, movement, sensor noise, or a short-lived event. Requiring a majority within a recent window detects a sustained pattern and reduces false alarms.

### Q93. Why is the policy implemented as a pure function?

Pure logic can be exhaustively unit-tested without a device, Android framework, database, or real clock. It also returns explicit reasons such as not sustained, cooldown, muted, or fire.

### Q94. Why is the cooldown ten minutes?

The cooldown prevents repeated notifications after the user has already been informed. Continuous alerts during one stressful period would create nuisance and notification fatigue.

### Q95. Does the cooldown survive an app restart?

Yes. The last alert event is read from persistent storage rather than relying only on memory, so killing the app cannot reset the cooldown.

### Q96. What is the difference between muting alerts and Workout Mode?

Muting suppresses notifications and vibration while predictions continue to be generated and stored. Workout Mode intentionally skips stress inference and prediction storage for real watch readings so exercise physiology does not contaminate stress history.

### Q97. Why is Workout Mode manual?

The current watch payload contains heart rate, daily steps, and sample age, but not exercise-session state or reliable movement intensity. Automatic classification would require richer context and validation. Manual mode is more honest than guessing.

### Q98. What happens while Workout Mode is active?

Live vitals and daily step information still update, and the workout session records duration, pauses, heart-rate statistics, and steps. Real watch samples do not enter stress inference, trends, or the alert window.

### Q99. How are alerts generated on the watch?

The phone sends an alert-active state with a feedback identifier to the watch. The watch notification manager posts a watch-owned OS notification and vibration. It records the last handled alert ID so the same alert is not repeatedly posted.

### Q100. Why use an OS notification instead of an in-app popup?

An OS notification can appear while the watch app is closed, follows Wear OS interaction patterns, supports vibration, and is visible in the notification stream. An in-app popup would require the app to be open.

### Q101. What actions are available from a high-stress alert?

The phone flow supports checking in, muting alerts, and opening the assistant through “Talk it through.” This reduces the distance between detection and a useful next action.

### Q102. Why collect alert feedback?

The user can confirm whether they were stressed and optionally provide severity. This creates human labels that can reveal false positives and support later calibration or retraining research.

### Q103. Why snapshot features when the alert fires?

The user may respond later after their vitals, sleep, steps, or profile have changed. Capturing model version, probabilities, sensor inputs, profile inputs, and extrapolation status at alert time prevents joining feedback to the wrong context.

### Q104. Can alert-triggered feedback alone retrain the classifier?

No. It is selected from cases the model already predicted positive, so it can estimate positive predictive value and study false positives but cannot reveal enough false negatives. Future collection must sample both predicted classes and split evaluation by user, not by row.

### Q105. How is the alert system demonstrated safely during a viva?

Debug-only broadcast receivers and a one-click script create a simulated high-stress state. They allow the UI, notification, vibration, and cross-device flow to be demonstrated without corrupting production feedback rows or waiting for real stress.

---

# 8. Supabase, Authentication, and Background Synchronization

### Q106. Why use Supabase?

Supabase provides authentication, Postgres, Row Level Security, serverless Edge Functions, and a Kotlin client in one platform. This reduced backend boilerplate while retaining SQL constraints and explicit ownership policies.

### Q107. Why not Firebase?

Firebase would also be valid, but the project benefits from relational Postgres tables, SQL migrations, natural unique constraints, and Row Level Security policies. Supabase also hosts the Edge Function that protects the Hugging Face token.

### Q108. Which authentication methods are supported?

The Android application supports email/password and Google sign-in through Supabase Auth. Google identity is obtained with Android Credential Manager and exchanged with Supabase using an ID token.

### Q109. Why use Credential Manager instead of `GoogleSignInClient`?

Credential Manager is the modern Android identity API and avoids building new work on the deprecated sign-in client. It also provides a unified credential flow.

### Q110. Why does Google configuration require a web client ID for an Android app?

The Android Credential Manager obtains an ID token whose audience must match the OAuth client configured for the backend token exchange. `serverClientId` is therefore the web client ID; the Android OAuth client is still needed to authorize the package name and signing certificate.

### Q111. Why were SHA fingerprints required?

Google must verify that the requesting APK has the authorized package name and signing certificate. Debug builds from different computers often use different debug certificates, so each relevant fingerprint must be registered or a shared signing configuration must be used.

### Q112. Is the Supabase publishable key secret?

No. It is designed to be present in clients. Security comes from authenticated JWTs, database constraints, and RLS. The app includes a guard that refuses a `service_role` key because that privileged secret must never be shipped.

### Q113. What is Row Level Security?

RLS is database-enforced authorization. Policies compare each row's `user_id` with `auth.uid()` from the verified JWT, preventing one authenticated user from reading or writing another user's records even if the client is modified.

### Q114. Why filter by `user_id` in application queries if RLS already exists?

The explicit filter limits query work and documents intent, while RLS remains the security boundary. Defense in depth means a missing client filter does not become a data breach.

### Q115. Why synchronize with WorkManager?

WorkManager is intended for deferrable, persistent background work. A periodic job with a connected-network constraint can resume after process death and lets Android batch radio usage rather than maintaining a custom connectivity service.

### Q116. How often is synchronization scheduled?

The documented periodic work interval is 30 minutes with a connected-network constraint. Manual or screen-level refreshes can request current data, but prediction never waits for sync.

### Q117. How are duplicate uploads prevented?

Cloud tables use natural unique keys such as `(user_id, recorded_at)`. The worker upserts or ignores duplicates and marks a Room row synced only after a successful server response. A retry therefore resends safely rather than losing or duplicating an event.

### Q118. Why not use Room's local autoincrement ID as the cloud identity?

It restarts after reinstall and is meaningful only within one local database. A user and event timestamp form a more stable synchronization key under the five-second send floor.

### Q119. What data is synchronized?

Predictions, latency metrics, actual alert events, completed stress feedback, health checklists, completed workout summaries, profile data, and chat sessions/messages are represented in Supabase. Daily step totals remain local input state rather than a cloud stress record.

### Q120. Why is synchronization outside `StressPipeline`?

Inference and alerting must remain low-latency and offline-capable. Enqueuing network work for every prediction would couple cloud availability and radio operations to the critical path.

---

# 9. Sleep, Health Connect, Trends, and Recommendations

### Q121. Where does sleep data come from?

The phone reads `SleepSessionRecord` data from Health Connect. In practice, a provider such as Samsung Health must write the data into Health Connect; pairing a watch alone does not guarantee records exist.

### Q122. Why does sleep not come directly from the watch app?

The Wear OS Health Services path used by this project provides heart rate and steps, not the required sleep-session data. Sleep therefore comes through the phone's Health Connect ecosystem.

### Q123. How are fragmented sleep sessions handled?

Sessions are assigned to the local date on which they end, nearby fragments within two hours are joined, the longest group is treated as main sleep, and other groups are treated as naps. Overlaps are counted once.

### Q124. What happens if sleep data is unavailable?

The pipeline uses a documented assumed value based on training data and labels it as assumed rather than presenting it as measured. This preserves inference while exposing reduced data quality.

### Q125. Is oxygen saturation used by the stress model?

No. If permission is granted, the sleep screen can display average oxygen saturation samples within sleep windows, but oxygen is informational and is not among the 22 model features.

### Q126. How are Trends calculated?

The Android trends repository aggregates Room prediction rows over a seven-day window. Stress, vitals, and activity use shared summary logic so the charts and recommendation policy cannot disagree about which readings count.

### Q127. Why treat sparse data as a separate state?

One day of readings is data, but it is not a meaningful week-long trend. The UI distinguishes no data from insufficient spread and reports the number of observed days.

### Q128. Why are separate chart scales used?

Heart rate is around tens, sleep around single digits, and activity around thousands. Plotting all values on one axis would flatten smaller signals and make the chart misleading.

### Q129. How is a health-check recommendation produced?

It is a transparent rule-based score using recent high-stress days, checklist conditions, sleep, activity, elevated heart rate, and age. The result is a wellness recommendation, not a learned medical diagnosis.

### Q130. Why use rules rather than another ML model for checkup recommendations?

The project does not have clinically labelled data for recommending medical checkups. A rule-based policy is deterministic, explainable, testable, and safer than inventing a medical predictor from unsuitable data.

### Q131. What happens with fewer than three days of data?

The result is `NOT_ENOUGH_DATA`, not a low-risk score. Absence of evidence must not be interpreted as evidence of low risk.

### Q132. Why are user activity and sleep goals separate from model inputs?

Goals are motivational UI preferences. Changing a target must not alter measured data or manipulate the prediction feature. The model receives resolved actual inputs, not the user's desired values.

---

# 10. AI Assistant and Llama 3.1 8B Instruct

### Q133. What is the assistant's purpose?

The stress model tells the user what the system estimated; the assistant offers supportive conversation, grounding, breathing guidance, and reflection. It is not the prediction engine and is not a therapist.

### Q134. Which language model is used?

The Edge Function requests `meta-llama/Llama-3.1-8B-Instruct` through Hugging Face's OpenAI-compatible chat-completions router.

### Q135. Why choose Llama 3.1 8B Instruct?

It is instruction-tuned for conversational use and offers a practical quality, latency, and cost balance for bounded supportive dialogue. The 70B and 405B variants would require more inference resources without being necessary for this limited feature.

### Q136. Why choose the Instruct variant rather than the base model?

The base model predicts continuations. The Instruct model has been tuned to follow user/system instructions and conduct dialogue, making it more suitable for an assistant with safety boundaries.

### Q137. Why use Hugging Face?

Hugging Face exposes a standard chat-completion API and makes the model replaceable without hosting GPU infrastructure. The router also separates the app from provider-specific serving details.

### Q138. Why not run Llama on the phone?

An 8-billion-parameter model would add major storage, memory, battery, thermal, and startup costs. The project keeps the lightweight structured predictor on-device and uses cloud inference only for optional conversation.

### Q139. Why not use a counselling fine-tune?

The selected general instruct model has documented behavior and is constrained by a system prompt visible in the repository. A community counselling fine-tune may have unclear training data, consent, safety evaluation, and behavior, making it harder to defend academically.

### Q140. Why not use ChatGPT or Gemini?

Those would be valid alternatives. Llama through Hugging Face was chosen for open-weight transparency, accessible integration, model flexibility, and suitability for the bounded prototype. The defense should be “best fit for our constraints,” not “universally better.”

### Q141. Does the app call Hugging Face directly?

No. The Android app calls a Supabase Edge Function. The function owns the Hugging Face token, request validation, system prompt, crisis routing, timeout, and fallback behavior.

### Q142. Why must the token remain on the backend?

An APK can be unpacked and inspected. A token embedded in it is effectively public and could be abused. The token is stored as a Supabase secret and is never returned to the client.

### Q143. What request limits are used?

The Edge Function rejects messages over 2,000 characters, includes only the last 12 conversation turns, caps output at 300 tokens, uses temperature 0.7, and applies a 25-second upstream timeout.

### Q144. Why limit chat history?

Sending the entire transcript would make every request grow in cost, latency, and privacy exposure. Twelve recent turns preserve short conversational context while bounding the payload.

### Q145. Why use temperature 0.7?

It permits enough variation to avoid rigid form-letter responses while remaining moderate enough for the system prompt to guide tone and boundaries. It is not set extremely high because creative unpredictability is undesirable in a wellness context.

### Q146. Does the assistant calculate the stress score?

No. The phone's ONNX ensemble calculates stress. The assistant receives selected context only to explain and discuss the existing result.

### Q147. How does the assistant explain why stress was predicted?

`StressAttribution` re-runs the real ensemble after replacing one live input at a time with its training median. The drop in high-stress probability estimates that feature's single-factor contribution. Static profile influence is measured separately.

### Q148. Why use model ablation instead of a simple rule such as HR above 90?

A rule can contradict the actual ensemble. Ablation asks the deployed model how much its output changes and therefore produces a model-faithful explanation rather than a plausible story.

### Q149. What is the limitation of the attribution method?

One-at-a-time replacement does not capture interactions. If heart rate matters only when sleep is short, the individual impacts may look small. SHAP could capture interactions but would add complexity and computation.

### Q150. How are crisis messages handled?

Phrase-based detection runs before the language model. A match returns a fixed, reviewed response containing crisis contacts, so the risky message never reaches Llama. The detector deliberately favors false positives over false negatives.

### Q151. Why is a system prompt not sufficient for crisis safety?

Language models can ignore, misunderstand, or be persuaded around instructions. A deterministic pre-check provides behavior whose wording can be tested and reviewed in advance.

### Q152. Why is the crisis detector duplicated on the phone?

If the network fails, sending a crisis message directly to a breathing fallback would be unsafe. The local detector can still return phone numbers. Both server and client implementations must be tested to prevent silent divergence.

### Q153. What happens if Hugging Face is unavailable?

The Edge Function returns a controlled unavailable/breathing response rather than exposing an error. The Android repository also provides offline handling. Core stress monitoring continues because it does not depend on the assistant.

### Q154. How are chat sessions stored?

Supabase tables store sessions and messages behind RLS. The app can create, resume, list, and delete sessions. Chat tables allow deletion because mental-health conversations are especially sensitive.

### Q155. What health data reaches Hugging Face?

The current context can include heart rate, steps/activity, sleep, and the stress explanation. This is an explicit privacy trade-off and is disclosed in the assistant UI. A more private future version could send relative descriptions or host a model under tighter control.

### Q156. Is the assistant clinically validated?

No. It is constrained supportive software. It must not diagnose, recommend medication changes, or replace professional help. Its quality can be evaluated for relevance, safety, consistency, and usability, but not claimed as clinical effectiveness.

---

# 11. Web Application and Report Generation

### Q157. Why build a web application in addition to Android?

The phone supports live interaction, while the web surface is better for longer history review, larger charts, settings, and downloadable reports. Both use the same authenticated Supabase data rather than creating a separate health-data silo.

### Q158. Which web technologies are used?

The web app uses Next.js, React, TypeScript, Supabase SSR, Recharts, TanStack Table, Radix UI, Zod, Vitest, and Playwright. Optional report infrastructure uses AWS Lambda and S3.

### Q159. Why use Next.js?

It supports server-side authenticated data access, route handlers, protected layouts, loading/error states, and a mature React ecosystem. Server Components also let the application aggregate sensitive rows before sending only display data to the browser.

### Q160. Why TypeScript?

TypeScript makes data contracts explicit across database rows, chart aggregates, validation, and report payloads. It catches many shape mismatches before runtime.

### Q161. How does web authentication work?

Supabase SSR clients manage the authenticated session through server-readable cookies. Protected routes obtain the current user on the server, and database queries remain protected by RLS.

### Q162. How are time zones handled?

The browser supplies its IANA time-zone name in a first-party cookie. Server logic converts local calendar ranges into UTC boundaries, including daylight-saving changes. This prevents late-night records from appearing under the wrong day.

### Q163. Why represent missing chart days as `null` rather than zero?

Zero means a measured value of zero; `null` means no observation. Recharts therefore leaves a gap instead of implying a healthy or inactive measurement that never occurred.

### Q164. Why are raw prediction rows not sent to chart components?

Server-side aggregation reduces exposure and payload size. The browser receives daily summaries needed for visualization rather than every health event.

### Q165. What does the web Trends page show?

It provides seven- and thirty-day views for stressed-reading proportion, average heart rate, average sleep input, and average resolved activity input. Only synchronized cloud readings can appear.

### Q166. What does the History page show?

It provides bounded, paginated views of predictions, alerts/feedback, and workouts with local-date filters. Raw latency data and unnecessary sensitive snapshots are excluded from normal personal review.

### Q167. How are downloadable reports protected?

The report route checks same-origin requests, authenticates the user, validates input with Zod, applies date/row/payload limits, rate-limits requests, queries only that user, and escapes CSV formula prefixes. When AWS is configured, the Lambda stores output in a private encrypted S3 bucket with one-day lifecycle expiry and returns a ten-minute download URL.

### Q168. Why protect against CSV formula injection?

Spreadsheet programs may execute cells beginning with `=`, `+`, `-`, or `@` as formulas. Prefixing such content prevents synchronized user-controlled text from becoming an executable spreadsheet expression.

### Q169. Why use AWS Lambda/S3 when the web app already runs on Next.js?

Report generation and short-lived file delivery are bounded server tasks. Lambda isolates the work, S3 provides private temporary storage, and presigned URLs avoid streaming large generated files through the application server. The app still has a direct CSV fallback when AWS is not configured.

### Q170. What limitations exist in the current web data?

The web only sees rows already synchronized from Android. It cannot show unsynced local readings, complete sleep sessions, or complete step history because those are not independent cloud streams; its vitals charts summarize the input snapshots stored with predictions.

---

# 12. UI/UX, Themes, Accessibility, and Branding

### Q171. What was the mobile redesign trying to achieve?

It prioritizes the current stress state, then explains contributing signals and offers one useful action. The visual system is calm and supportive because many users may open the app while already stressed.

### Q172. How do the day and night themes work?

`TimeThemeManager` selects day from 06:00 to before 18:00 and night otherwise, based on local device time. Greetings separately distinguish morning, afternoon, and night. Debug builds can force either theme for verification.

### Q173. Why not rely only on color for stress status?

Color-vision differences and accessibility requirements make color alone insufficient. The interface also uses labels, numbers, icons, and text states.

### Q174. What accessibility measures were considered?

The design targets at least 48 dp touch controls, content descriptions for icon-only actions, readable contrast, insets, keyboard behavior, and layouts that tolerate increased font scale. Missing and stale values are described in text rather than hidden.

### Q175. Why use XML views on phone and Compose on the watch?

The existing phone application is an XML/AppCompat project, so preserving it reduces regression risk. The Wear module is already Compose-based, which is well suited to round responsive layouts and watch-specific components.

### Q176. Why add tiles and complications?

Wearable interaction is glance-driven. Tiles and complications expose current state without requiring the user to open and navigate the full watch application.

### Q177. Why was app branding technically non-trivial?

Adaptive Android icons contain separate foreground and background layers and are masked differently by launchers. The logo must stay inside the safe zone so it remains centered on both phone and round watch masks.

---

# 13. Security and Privacy

### Q178. What security controls are implemented?

The project uses authenticated Supabase sessions, RLS, server-side API secrets, input validation, local-first storage, HTTPS-based backend calls, report rate/size limits, CSV injection protection, private report storage, and encrypted watch payloads. It also underwent external Android penetration testing.

### Q179. Is the watch encryption production-grade?

No. The current code uses AES/ECB with a hardcoded 128-bit key duplicated in both modules. It demonstrates encryption in the prototype but does not provide secure key management or semantic security. A production design should use authenticated encryption such as AES-GCM with per-installation keys stored in Android Keystore and a safe pairing/key-exchange process.

### Q180. Why is AES/ECB weak?

ECB encrypts identical plaintext blocks into identical ciphertext blocks and provides no integrity/authentication. A hardcoded key can also be recovered from the APK. Encryption without authentication cannot reliably detect tampering.

### Q181. Then why include the current encryption at all?

It demonstrates where encryption and decryption fit in the transport architecture and prevents casual plaintext inspection. The correct defense is to call it a prototype placeholder and present key management plus AES-GCM as planned remediation—not to claim it is secure production cryptography.

### Q182. Which secrets are safe to place in the Android build?

Only public client configuration such as the Supabase URL, publishable key, and OAuth client ID. Privileged service-role keys, Hugging Face tokens, Google client secrets, and AWS credentials must remain server-side.

### Q183. Does `local.properties` make an embedded secret safe?

It prevents accidental Git commits, but a value compiled into an APK can still be extracted. It is configuration hygiene, not runtime secret protection.

### Q184. How is the Hugging Face token protected?

It is stored as a Supabase Edge Function secret. The phone sends an authenticated request to the function and never receives the token.

### Q185. How is cross-user data access prevented?

Every user-owned Supabase table enables RLS with policies bound to `auth.uid()`. The web and mobile clients also query by current user, but database enforcement is the final boundary.

### Q186. What health data leaves the phone?

Synchronized predictions, latency records, actual alerts, completed feedback, workouts, checklist/profile data, and chat records reach Supabase. Current health context can also reach Hugging Face when the user uses the assistant. Live inference itself remains local.

### Q187. How would you minimize privacy risk further?

Use data minimization, explicit consent, retention controls, a privacy policy, pseudonymous analytics, encrypted local storage where appropriate, relative rather than exact assistant context, a backend under project control, and deletion/export mechanisms.

### Q188. Why allow deletion of chat history but not individual stress-history rows?

Chat transcripts may contain especially sensitive free text, so users can delete sessions directly. Stress-history tables follow an account-level deletion model with cascading removal. This is a policy choice that should be clearly documented.

### Q189. How should you discuss the penetration test?

State the tester, scope, build type, methodology, tools, date, findings by severity, and remediation status exactly as written in the report. Separate “identified” from “fixed” and never claim a clean test if findings remain.

### Q190. Why perform penetration testing on an academic prototype?

The app handles authentication, health information, API communication, local storage, and exported reports. Functional testing cannot reveal insecure storage, exposed secrets, weak transport, authorization flaws, or component misconfiguration. Penetration testing evaluates these abuse cases.

### Q191. What should be rechecked after security fixes?

The specific findings should be verified against the remediated build, and regression testing should ensure authentication, sync, watch communication, and notifications still function. If the external tester did not perform verification, say that remediation is implemented or planned but not independently revalidated.

#### Penetration-test facts you must fill from the report

- Tester/company: **[insert exact name]**
- Test date and application version: **[insert]**
- Methodology/standard: **[insert, for example OWASP MASVS/MSTG only if the report says so]**
- Tools used: **[insert exact tools]**
- Findings by severity: **[insert exact counts]**
- Findings already fixed: **[insert]**
- Findings remaining and accepted risk: **[insert]**

---

# 14. Testing, Performance, and Quality Assurance

### Q192. What types of testing were performed?

The repository contains JVM unit tests for pure logic, Android instrumented tests for Room/UI/ONNX parity, Edge Function safety tests, web unit/component tests with Vitest, browser end-to-end tests with Playwright, physical phone/watch testing through ADB, and external penetration testing.

### Q193. What do the JVM unit tests cover?

They cover feature construction, validation, alert smoothing/cooldown, step history, sample-age parsing, staleness, attribution, sync mapping, recommendations, crisis detection, workout calculations, Health Connect reconciliation, backend-key guards, and watch-side store behavior.

### Q194. What do instrumented Android tests cover?

They cover real Room DAO behavior and migrations, trends and local user-data behavior, plus ONNX parity using packaged model assets and fixed Python-generated samples.

### Q195. Why are model parity tests instrumented rather than ordinary JVM tests?

They must execute the Android ONNX runtime and load actual Android assets in an environment close to the deployed application. A plain JVM test would not prove the mobile runtime and packaged graphs behave identically.

### Q196. What do Edge Function safety tests cover?

They test crisis phrases, false-positive phrases, and the enforced extrapolation caveat. The implementation documentation notes that the tests were written but had not yet been executed on a machine without Deno; that must be completed before claiming they passed.

### Q197. What web testing is present?

Vitest and Testing Library cover authentication helpers/forms, dashboard metrics, trends aggregation, report validation, CSV/report behavior, settings, and components. Playwright specifications cover public navigation, authentication, dashboard, history, trends, and visual QA.

### Q198. Why test on physical devices?

Real watches and phones expose Health Services permission behavior, OEM background restrictions, Bluetooth/Wi-Fi routing, sensor batching, vibration, notification channels, and battery/lifecycle behavior that emulators cannot reproduce faithfully.

### Q199. What is User Acceptance Testing intended to add?

Technical tests prove requirements and correctness; UAT evaluates whether target users understand the score, alerts, trends, and actions and can complete real tasks. It should collect structured task success, usability feedback, confusion points, and acceptance criteria.

### Q200. What should a UAT plan include?

Define representative participants, consent, scenarios, expected outcomes, task completion measures, a short usability questionnaire, defect severity, privacy handling, and a process for deciding which feedback becomes a final change.

### Q201. Was battery performance measured?

No empirical battery-drain figure is documented. The design reduces expected cost through passive batching, send throttling, warm model sessions, lifecycle cleanup, and scheduled sync, but architectural reasoning is not the same as a measured battery benchmark.

### Q202. Why is that distinction important?

Claiming measured efficiency without measurements is scientifically weak. The correct statement is that battery-aware choices were implemented and battery measurement remains future validation work.

### Q203. How do you test high-stress alerts without making someone stressed?

Debug-only components inject a deterministic high-stress state. This verifies notifications and watch vibration without treating simulated data as genuine user feedback.

### Q204. What quality checks protect database upgrades?

Room schema JSON files are committed, schema export is enabled, migrations are explicit, and device tests open old schemas through Room and verify that records survive.

### Q205. What quality checks protect report generation?

The web route performs authentication, origin checking, Zod validation, date and row limits, payload limits, rate limiting, CSV formula escaping, no-store cache headers, and tests for report normalization and routing.

---

# 15. Deployment, Build, and Maintenance

### Q206. How are the Android applications built?

The Gradle project has separate `app` and `wear` application modules. Debug APKs can be assembled independently, while production deployment requires release signing, protected configuration, and final optimization/testing.

### Q207. Why must the phone and watch builds use compatible signing?

Wear OS Data Layer communication associates applications by package identity and signing certificate. Installing phone and watch APKs signed by unrelated debug keystores can break communication even if the package names match.

### Q208. Why did pulling Git not fix a friend's installed watch app?

Git changes source code, not installed APKs. The updated `wear` module must be rebuilt and installed on the watch, and the phone module must come from a compatible commit/signature.

### Q209. What is required before production deployment?

Use release signing, move prototype cryptography to production key management, rotate exposed tokens, apply penetration-test remediation, execute all safety tests, complete UAT, define privacy/retention policy, configure production Supabase and OAuth, enable release shrinking after rules are verified, and test upgrades rather than only clean installs.

### Q210. Why is `isMinifyEnabled` currently false important?

The release configuration does not currently shrink or obfuscate code. Enabling R8 can reduce size and make reverse engineering harder, but it is not a security boundary and must be tested with ONNX, serialization, Supabase, and reflection-related libraries.

### Q211. How is the backend deployed?

Supabase migrations define the schema and RLS policies, the Hugging Face token is added as an Edge Function secret, and the chat function is deployed separately. The web application receives only public/server-appropriate environment values for each deployment environment.

### Q212. How should development, staging, and production differ?

They should use separate projects or isolated credentials, datasets, OAuth redirect configuration, signing keys, report infrastructure, and monitoring. Test users and debug alert triggers should not leak into production.

### Q213. How is the web application deployed?

The Next.js application can be deployed to a compatible Node hosting platform such as Vercel. Supabase environment variables are configured by environment, and the optional AWS Lambda/S3 report stack is deployed separately with narrowly scoped credentials.

---

# 16. Limitations and Difficult Panel Questions

### Q214. If occupation influences the model more than live data, is this really wearable stress detection?

It is a serious validity limitation. The system does incorporate live inputs, but the dataset makes occupation a strong proxy for stress. The correct defense is that FYP-II successfully implements and validates the end-to-end engineering pipeline while the research finding demonstrates why a production physiological model needs better longitudinal labelled data.

### Q215. Why should anyone trust an 88.77% accuracy figure if there is leakage?

They should treat it as the result of the documented inherited evaluation protocol, not an unbiased estimate of real-world clinical performance. The project explicitly identifies resampling-before-split leakage and proposes training-only resampling and user-level splitting as future corrections.

### Q216. Does a high heart rate necessarily mean stress?

No. Exercise, illness, caffeine, temperature, and many other factors affect heart rate. That is why alerts require a pattern, Workout Mode excludes exercise sessions, and the product avoids diagnosis.

### Q217. Why not use HRV, skin temperature, or EDA?

Those can strengthen stress detection, but they were not reliably available through the selected device/API pipeline and were not present in the training data. Adding unsupported features to the UI or model would be misleading.

### Q218. Is the app's “45% stress” scientifically calibrated?

No. It is a presentation score derived from class probabilities using fixed anchors. It is useful for consistent UI but must not be described as a clinical probability, measured stress hormone level, or validated severity percentage.

### Q219. Why retain a binary model if the UI shows Normal, Elevated, and High-like visuals?

The deployed classifier is binary. UI labels must ultimately map to the binary result and continuous display score without claiming a separately validated three-class model. The three-level bundle exists for evaluation but was not selected due weaker performance.

### Q220. Could the watch and phone disagree?

They can if the return message is delayed or the watch shows cached state. The phone is the source of truth and publishes the already-converted score/label. Staleness labels and timestamps make delayed state visible.

### Q221. Is AES encryption enough to claim secure communication?

Not in the current implementation. AES is only a primitive; mode, integrity, key storage, rotation, and exchange matter. The current hardcoded AES/ECB design is a demonstration placeholder and must be remediated before a production security claim.

### Q222. What is the single biggest future ML improvement?

Collect a longitudinal dataset where physiological signals and self-reported stress are observed together across diverse users, then split evaluation by person. This would reduce occupation proxy bias and test generalization to unseen users.

### Q223. What is the single biggest future engineering improvement?

A defensible answer is production security hardening: authenticated watch encryption with managed keys, completed penetration-test remediation, release signing, privacy controls, monitoring, and verified deployment environments.

### Q224. What would you do with more time?

Complete UAT, measure battery drain, correct the resampling/evaluation protocol, collect balanced user-level feedback, add richer activity context for automatic Workout Mode, strengthen cryptography, reduce assistant data exposure, and validate the full system across more phone/watch combinations.

### Q225. What is genuinely novel or valuable about the project?

The value is the integrated, offline-first pipeline across real wearable sensing, reproducible on-device ensemble inference, sustained alerts, user feedback, explainability, cross-device UI, cloud restoration, web analytics, and crisis-aware support. The project also documents failures and limitations rather than hiding them.

---

# 17. Rapid-Fire Definitions

### What is ONNX?

An interoperable model representation that allows models trained in different libraries to run in a common inference runtime.

### What is inference?

Using a trained model to generate an output for new input data.

### What is precision?

Among samples predicted as stressed, the proportion that are actually stressed in the labelled evaluation data.

### What is recall?

Among labelled stressed samples, the proportion the model correctly detects.

### What is F1-score?

The harmonic mean of precision and recall.

### What is a confusion matrix?

A table showing correct and incorrect predictions for each class, including false positives and false negatives.

### What is overfitting?

Learning patterns specific to training data that do not generalize to unseen users or environments.

### What is data leakage?

Information from the evaluation set influencing training, making measured performance overly optimistic.

### What is extrapolation?

Predicting for an input outside the range represented in training data. Tree models usually clamp to learned boundary leaves rather than learning behavior beyond the range.

### What is RLS?

Row Level Security: database policies that authorize access separately for each row based on the authenticated user.

### What is idempotency?

Repeating the same operation has the same final effect, such as retrying an upload without creating duplicates.

### What is WorkManager?

Android's API for persistent, deferrable background work with constraints such as network availability.

### What is a cold start?

The first operation after process/model initialization, which includes one-time loading cost.

### What is model attribution?

A method for estimating which inputs contributed to a particular prediction.

### What is UAT?

User Acceptance Testing: validating that target users can use the system successfully and that it meets agreed user-facing requirements.

---

# 18. Claims to Avoid During the Defense

Do **not** say:

- “The model medically diagnoses stress.”
- “The score is the user's exact stress percentage.”
- “The app uses raw BLE/GATT.”
- “All data stays on the device.” Chat context and synchronized records can leave it.
- “The watch calculates stress.” The phone performs inference.
- “Llama calculates the stress reading.” It only provides conversation.
- “The system works fully offline.” Detection does; generated chat and cloud sync do not.
- “The AES implementation is secure for production.” It is a placeholder.
- “The 88.77% result proves real-world clinical accuracy.” It is a dataset holdout result with disclosed leakage/bias.
- “Penetration testing means there are no vulnerabilities.” It reports findings within a defined scope and time.
- “The assistant is a therapist.”
- “Hugging Face is always free or unlimited.”
- “A publishable Supabase key is secret.” It is protected by RLS, not secrecy.
- “Battery efficiency was proven.” Battery-aware design exists, but no drain benchmark is documented.

---

# 19. Suggested Closing Answer

If the panel asks, “What did you achieve in FYP-II?”, a concise answer is:

> We converted the evaluated stress models into a reproducible Android ONNX ensemble, built a background wearable-to-phone inference pipeline, added sustained alerts and native Wear OS feedback, implemented offline-first history with secure cloud synchronization and restoration, created a day/night mobile experience and a web analytics portal, and added a server-protected, crisis-aware Llama assistant. We also tested model parity, database migrations, alert logic, web flows, real devices, and application security. Just as importantly, we measured and documented the dataset bias, extrapolation, latency boundary, battery-testing gap, and prototype encryption weakness instead of presenting the system as clinically validated.

---

# 20. Evidence Map

Use these files if the panel asks where a claim is implemented:

| Claim | Main evidence |
|---|---|
| Dataset preparation and SMOTENC | `ml_engine/prepare_dataset.py` |
| Model comparison/tuning | `ml_engine/optimize_ml_engine.py`, tuning reports |
| ONNX export | `ml_engine/export_mobile_model.py` |
| Shipped model contract | `app/src/main/assets/stress_model/stressguard_mobile_manifest.json` |
| Android inference | `StressInferenceService.kt`, `StressFeatureBuilder.kt` |
| Model parity | `StressInferenceParityTest.kt`, `parity_samples.json` |
| Watch sensing | `PassiveVitalsService.kt`, `MainActivity.kt` in `wear/` |
| Watch transport | both `WatchProtocol.kt` files, `VitalReceiverService.kt` |
| Watch state return | `WatchStatePublisher.kt`, `WatchStateListenerService.kt` |
| Alerts | `StressAlertPolicy.kt`, `StressAlertManager.kt` |
| Watch notifications | `WearStressNotificationManager.kt` |
| Workout isolation | `WorkoutSessionRepository.kt`, `StressPipeline.kt` |
| Room database | `data/local/Entities.kt`, `Daos.kt`, `StressGuardDatabase.kt` |
| Background sync | `SupabaseSyncWorker.kt`, migrations in `supabase/migrations/` |
| Google/Supabase authentication | `AuthRepository.kt`, `LoginActivity.kt` |
| Trends | `TrendsRepository.kt`, `TrendsActivity.kt` |
| Health recommendation | `RecommendationPolicy.kt` |
| Assistant backend | `supabase/functions/chat/index.ts` |
| Crisis safety | `supabase/functions/chat/safety.ts`, `CrisisCheck.kt` |
| Explanation/attribution | `StressAttribution.kt` |
| Day/night theme | `TimeThemeManager.kt` |
| Web dashboard/history/trends | `web/app/`, `web/lib/dashboard/`, `web/lib/history/`, `web/lib/trends/` |
| Reports | `web/app/api/reports/`, `web/infra/aws/` |
| Known ML limitations | `docs/model-limitations.md` |
| System-wide implementation evidence | `docs/implementation.md`, `docs/architecture-notes.md` |

## Official references

- Meta Llama 3.1 8B Instruct model card: <https://huggingface.co/meta-llama/Llama-3.1-8B-Instruct>
- Hugging Face chat-completion API: <https://huggingface.co/docs/inference-providers/tasks/chat-completion>
- Android Health Services: <https://developer.android.com/health-and-fitness/health-services>
- Wear OS Data Layer: <https://developer.android.com/training/wearables/data/overview>
- Android Health Connect: <https://developer.android.com/health-and-fitness/guides/health-connect>
- Supabase Row Level Security: <https://supabase.com/docs/guides/database/postgres/row-level-security>
- ONNX Runtime Android: <https://onnxruntime.ai/docs/get-started/with-java.html>

