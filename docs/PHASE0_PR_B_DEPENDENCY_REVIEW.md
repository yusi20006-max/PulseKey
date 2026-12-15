# Phase 0 PR B: dependency and build review

## Firebase and Google Services

The application source does not initialize Firebase or import Firebase AI, App Check, Authentication, or Firestore APIs. Provider health checks and inference requests are implemented directly with OkHttp; Retrofit/Moshi are also used by the app's networking layer.

There is no `google-services.json` in the repository. The Google Services Gradle plugin was configured with a warning-only missing-file strategy, while Firebase AI and both App Check artifacts were added to the app module without corresponding source usage.

Decision: remove the Firebase BOM, Firebase AI, App Check dependencies, Google Services plugin and their version-catalog entries. This avoids packaging unused Firebase SDKs and prevents CI from depending on a Firebase configuration file that the app does not use.

## Secrets Gradle plugin

The app accepts provider credentials in its Add Endpoint screen and stores them in the local Room database. No source file references generated Secrets Gradle Plugin fields or `BuildConfig.GEMINI_API_KEY`. The checked-in `.env.example` contained only a commented placeholder. The Secrets Gradle Plugin and placeholder file were therefore removed; no credential value was present in that file.

This does not remove user-entered provider-key support. The API-key persistence and Android Keystore work is handled separately by Phase 0 PR A.

## Debug and release artifact policy

The Gradle debug signing configuration expects the standard Android debug keystore at the repository root. CI now generates an ephemeral keystore on each clean runner; `debug.keystore` remains ignored and is never committed.

The workflow uploads the debug APK only as a short-lived CI artifact. It no longer attaches a debug APK to a GitHub Release. Release signing remains separate and requires the configured release keystore credentials; this CI workflow does not create production releases.
