# Exercitium

A minimal, fully offline gym planner for two phones. Native Android (Kotlin, Jetpack Compose).

Install and test instructions: see [INSTALL.md](INSTALL.md). Releases with the APK: https://github.com/StoicStrides/GymTracker/releases

## Build

Every push is built by GitHub Actions (`.github/workflows/build.yml`):

- runs the unit tests and builds a release APK;
- fails if the final APK asks for any network permission;
- signs the APK with the release key from the repository secrets
  `EXERCITIUM_KEYSTORE_BASE64` and `EXERCITIUM_KEYSTORE_PASSWORD`;
- on main, publishes a GitHub release once per version when `release-notes/v<VERSION>.md` exists.

Without those secrets the build is a compile check only.

## Data rules

- One canonical unit is stored (kg, metres, seconds); units only change display and input.
- Backups are one versioned JSON file. Newer app versions always read older backups.
- No internet, accounts, cloud, analytics or AI services.
