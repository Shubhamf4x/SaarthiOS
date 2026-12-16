# SaarthiOS · In development

**Android driver companion · Pre-release 0.8.8**

SaarthiOS helps a driver compare ride offers from Uber Driver, Ola Driver, Rapido Captain and inDrive on one phone. The app is under active development. Real-world notification formats, timing and earnings detection still need testing with consenting drivers.

## How it works

1. Sign in, then open **Me → Connected apps**. Enable Android notification access and choose each driver app separately.
2. Go online in the original driver apps. When they post supported alerts, **Rides** lists detected offers. **Home** filters them by pickup distance and minimum fare.
3. Open the original provider to confirm availability and accept a trip. Offers disappear on removal or after at most 90 seconds.
4. **Map** shows pickups when alerts include explicit coordinates. **Earnings** lets you reconcile daily totals and costs. Optional completed-trip detection queues amounts for review.

The app has no access to a citywide dispatch feed. It cannot see offers shown exclusively inside another app. It never accepts a trip automatically. Verify trips and payouts with the provider. Use the app while parked.

## Build from source

Use JDK 17, Android SDK platform 37.0 and Build Tools 37.0.0, and the checked-in Gradle wrapper. The minimum Android version is 8.0 (API 26).

1. Clone this repository and open its root in Android Studio. Configure the Android SDK location locally.
2. Register the Android application `in.saarthi.driver` in a Firebase project you control. Add your signing certificate fingerprints and enable Google sign-in. Run `./gradlew :app:signingReport` to inspect local certificates.
3. Download the updated Firebase configuration, including the web OAuth client, to `app/google-services.json`. This file is excluded from Git. The build and tests require it. Real SMS verification requires a configured Firebase phone provider and billing.
4. Run the following commands. On Windows use `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease :app:lintRelease
```

| Build | Authentication | Intended use |
| --- | --- | --- |
| debug | Firebase | Development with real sign-in |
| internal | Google or simulated phone login | Private group testing with synthetic data |
| release | Firebase | Optimized unsigned bundle for separate signing and review |

**Internal builds have no phone identity verification.** Any ten digits and any six-digit code open a local profile. Anyone with access to that installation and number can reopen the profile. Use only synthetic numbers and data on dedicated devices. Never publish internal APKs. The app uses the same package ID across builds. Keep your signing key private.

```sh
./gradlew :app:assembleInternal
./gradlew :app:assembleInternal -PinternalAbi=arm64-v8a
```

The second command targets 64-bit ARM phones only. Both commands write to `app/build/outputs/apk/internal/`. The internal build uses the local debug signing certificate. A release bundle needs a separate signing key before distribution.

## Data and privacy

Android grants broad notification access. SaarthiOS filters by the selected app packages and the current Android user. Active offers stay in memory. Optional earnings detection stores the provider, time and amount locally. Profiles, rules, connection preferences and earnings persist in private app storage after sign-out. Clearing storage removes local records. Location access is optional and approximate. The map provider receives requests for the area being viewed.

Keep credentials, signing files and personal data out of commits, issues and screenshots. Report unexpected behaviour with the app version, Android version, provider and redacted reproduction steps.

## Credits

Built with Kotlin, Jetpack Compose, Firebase Authentication and [MapLibre](https://maplibre.org/). Maps by [OpenFreeMap](https://openfreemap.org/) © [OpenMapTiles](https://openmaptiles.org/), with data from [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). [Google Sans licence](app/src/main/assets/GoogleSans-OFL.txt).

SaarthiOS is independent of the listed ride platforms.
