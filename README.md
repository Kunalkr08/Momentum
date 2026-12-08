# Momentum

Momentum is a native Android habit-tracking app built with Kotlin and Jetpack Compose.
It is offline-first and stores habit definitions, dated progress, goals, journal
entries, finance transactions, budgets, categories, and preferences locally.

## Architecture

The initial project uses a single `app` module with Clean Architecture package
boundaries, so the domain and data layers can be separated without introducing
module overhead before their dependencies exist:

- `core/common` — shared, platform-independent UI and utility types.
- `core/designsystem` — theme tokens and reusable Compose components.
- `data/local` — Room database, entities, and DAOs.
- `data/preferences` — DataStore-backed user preferences.
- `data/repository` — repository implementations.
- `domain/model`, `domain/repository`, `domain/usecase` — business rules and contracts.
- `feature/<name>` — screen UI, state, and ViewModels.

The app includes onboarding and persistent profile/theme settings, a Today dashboard,
habit list and editor, habit history, Insights, Goals with habit-linked progress and
milestones, Calendar, Weekly Review, Daily Journal, automatic step tracking, and
personal finance screens. Activity reads aggregated steps from Health Connect when
authorized and otherwise can use the device step counter while Momentum is open.
Daily activity is persisted locally in Room; background Health Connect sync is
optional and may be deferred by Android.
Finance supports offline transaction create/edit/delete, date and text filtering,
category management, monthly category budgets, and spending summaries. Room keeps
habit definitions separate from dated logs and stores finance amounts in minor
currency units. Debug builds seed sample habit and finance data. Room schema snapshots
are stored in `app/schemas/`; schema changes use explicit migrations.

The supplied Figma board is visible in the current environment, but detailed frame
layers and exports are not accessible without signing in. The UI follows the visible
charcoal/green direction and the readable finance frames; exact per-frame comparison
remains outstanding.
Habit reminders can be created, edited, enabled, and removed in the habit editor.
They follow each habit's scheduled days and time zone, use Android notifications,
and are restored after app startup, reboot, or device time-zone changes. Android 13+
requires notification permission. Alarms use Android's inexact idle-friendly
scheduling API, so delivery may be delayed by the operating system.

## Build

Open the project in Android Studio or build it from the project root:

```shell
./gradlew :app:assembleDebug
```

The app supports system, light, and dark appearance modes. The initial palette follows
the supplied board's charcoal surfaces and green accent.

For the implemented screens, persistence model, test coverage, and current gaps, see
[docs/IMPLEMENTED_FEATURES.md](docs/IMPLEMENTED_FEATURES.md).

### Do we need a backend or DataStore?

The current app does not need a backend to provide its local, offline-first
functionality. Room is the persistent store for habits, history, goals, journal
entries, reminders, and Finance records. Preferences DataStore is also used for
small settings such as the profile name, onboarding state, selected interests, and
theme mode. These solve different persistence needs; DataStore does not replace
Room. A backend becomes necessary if Momentum adds accounts, cloud backup,
multi-device synchronization, or shared data.
