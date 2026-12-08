# Momentum implementation guide

This document describes what is currently implemented in the Android app. It is
an implementation snapshot, not a claim that every planned product feature or
every Figma detail is complete.

## Project and architecture

Momentum is a native Android application written in Kotlin with Jetpack Compose.
The project is currently a single `app` module, organized with Clean Architecture
boundaries rather than split into multiple Gradle modules:

- `core/designsystem` — theme, colors, typography, and shared Compose components.
- `core/di` — Hilt providers and repository bindings.
- `core/notification` — Android reminder scheduling and notification delivery.
- `data/local` — Room database, entities, DAOs, converters, and mappers.
- `data/preferences` — DataStore implementation for user preferences.
- `data/repository` — repository implementations backed by local storage.
- `domain/model`, `domain/repository`, `domain/usecase` — app models, contracts,
  date/schedule rules, and analytics.
- `feature/<feature>` — Compose screens and screen state/ViewModels.

Compose screens observe ViewModel state, and repositories expose local records as
Kotlin Flows. Hilt provides the database, DAOs, repositories, platform activity sources, and
schedulers. WorkManager uses the Hilt worker factory for optional activity sync.

## Implemented screens and flows

The app's primary navigation contains Today, Habits, Insights, Finance, and
Profile. Goals remain available from Profile. Additional screens are opened
from those destinations:

- **Onboarding and profile:** display name, interest areas, and settings.
- **Today:** daily habit overview and entry points to habit details, calendar,
  weekly review, journal, and the step summary.
- **Activity:** step dashboard, daily target, estimated metrics, hourly and
  weekly/monthly trends, personal record, source/permission status, and sync
  settings. It is reachable from the Today step card.
- **Habits:** active/paused habit list, create/edit habit, and habit detail/history.
- **Insights:** habit progress and analytics.
- **Goals:** goals, linked habits, and milestones.
- **Calendar:** calendar-based habit history.
- **Weekly review:** weekly progress summary.
- **Daily journal:** date-based journal entry and mood.
- **Personal finance:** dashboard, transaction list/editor/detail, category
  management, budgets, and finance analytics.

Finance is reachable from the bottom navigation and **Profile → Personal
finance**. Its nested routes use back navigation to return.

## Habit tracking and domain behavior

Habit definitions and daily logs are separate records. A habit stores its name,
description, category, icon/color, tracking type, target/unit, frequency, schedule,
rest days, status, time zone, and timestamps.

Supported tracking types are Boolean, numeric, duration, count, and time-based.
Habits can be daily or weekly, use a weekday schedule, have a weekly target count,
and be active, paused, or archived. A daily log is keyed by habit and date and
stores its value, status, optional time range/note, and snapshots of the target and
unit at the time of recording. This preserves historical interpretation when the
current habit target changes.

The domain calculates day states including rest, not due, not started, in progress,
completed, skipped, and missed. Rest days and unscheduled days are not counted as
misses. Analytics summarize planned, completed, skipped, and missed occurrences,
completion rate, and streaks, including weekly quotas.

The current day is resolved using the actual instant in each habit's time zone,
while historical display dates retain their day-boundary conversion. This avoids
logging today's progress against yesterday near a timezone boundary. Insights
recompute from the observed Room habit and log flows.

Goals represent longer-term outcomes. Users can link contributing habits and
create milestones; current goal progress is the completed check-ins among the
planned check-ins for those linked habits, not a separate numeric outcome metric.
Journal entries are stored by date with optional mood and text. Reminder
definitions belong to habits and have their own scheduled time, weekday mask,
and enabled state.

## Automatic steps and activity

The Activity feature uses Health Connect's aggregated `StepsRecord.COUNT_TOTAL`
as its preferred source, avoiding the addition of counts from multiple providers.
When Health Connect is unavailable or not authorized, the app can fall back to
Android's `TYPE_STEP_COUNTER` after the user grants `ACTIVITY_RECOGNITION`.
Sensor values are cumulative since boot; the app stores a checkpoint and handles
resets/reboots without adding the raw cumulative value to an existing Health
Connect total. Changing sources replaces that day's source total rather than
combining it.

Activity is stored locally in Room:

| Data | Tables |
| --- | --- |
| One record per local date | `daily_activity` |
| Goal, source preference, sync preference, and sensor checkpoint | `activity_settings` |
| Hourly step buckets | `activity_hourly` |

Schema version 3 adds these tables and migrates version 2 databases without
deleting existing data. Daily records have a unique date key, and hourly rows
reference their daily activity record. Distance, calories, and active minutes
are explicitly displayed as estimates derived from steps; no activity sample
data is seeded.

Health Connect step access is requested separately from Android physical
activity access. Periodic background sync is opt-in and requests Health
Connect's background-read permission only when enabled. WorkManager uses a
unique periodic job (15-minute minimum interval); Android may defer it, so it
does not provide real-time updates. The app also refreshes on foreground entry
and provides manual refresh. No continuous foreground service is used.

Health Connect imports at most the latest 30 days by default; older locally
stored records remain available. History access beyond that window is not
requested. The phone sensor is observed only while Momentum is foregrounded.
Because Android does not guarantee background sensor callbacks, the first
sensor reading after a new local day establishes a baseline; steps before that
reading can be missed when Health Connect is unavailable. This conservative
handling avoids assigning an unknown overnight delta to the wrong date.

## Finance

Finance is backed by Room and works without a network connection. It supports:

- Expense and income transactions with amount, category, merchant/description,
  date/time, payment method, recurring flag, and note.
- Editing and deleting transactions; searching and filtering by month, type, and
  category.
- Built-in and custom categories with icon, color, sort order, and transaction
  type. Deleting a category retains its transactions with no category assigned.
- Per-expense-category monthly budgets and configurable warning percentages.
- A monthly dashboard with spending, income, budget remaining, today's spend,
  previous-month comparison, expense trend, and recent transactions.
- Finance analytics.

Amounts are stored as integer minor currency units (paise for INR) to avoid
floating-point currency errors. The repository validates positive amounts,
required merchant/payment method, valid category/type combinations, and budget
limits.

Debug builds include sample habits and Finance data for development and visual
verification. Release builds do not seed sample transactions or sample habits.
Built-in Finance categories are available in either build type.

## Local persistence: Room and DataStore

### Room

Room is the persistent database for structured user-created records:

| Data | Tables |
| --- | --- |
| Habit categories and habits | `categories`, `habits` |
| Dated habit history | `habit_logs` |
| Goals and relationships | `goals`, `goal_milestones`, `goal_habit_cross_ref` |
| Reminders | `reminders` |
| Daily journal | `daily_journal` |
| Finance | `finance_categories`, `finance_transactions`, `finance_budgets` |
| Activity and steps | `daily_activity`, `activity_settings`, `activity_hourly` |

The database file is `momentum.db`. It currently uses schema version 3 and exports
Room schema snapshots under `app/schemas/`. Explicit migrations preserve data from
version 1 to 2 (Finance) and version 2 to 3 (Activity). Foreign keys and indexes
support relationships and common date/category/status queries.

### DataStore

Preferences DataStore stores small key/value settings: display name, selected
interest areas, theme mode (system/light/dark), and onboarding completion. It is
not the database for habits, logs, journal entries, goals, or transactions.

### Offline scope

Room and DataStore make the current app usable offline and preserve local data
across normal app restarts. Backend account registration and sign-in are now
available from **Profile → Account**. The account feature stores the refresh
token encrypted with an Android Keystore AES-GCM key; the short-lived access
token stays in memory. Signing in does not upload, replace, or delete local
records.

The debug build targets `http://10.0.2.2:8080/` for the Android Emulator. Set
`-PmomentumBackendUrl=http://<development-machine-LAN-IP>:8080/` for a physical
device on the same network, or set that property to the deployed HTTPS API URL.
Cleartext HTTP is enabled only in the debug manifest. Release builds use a
non-routable placeholder until `momentumBackendUrl` is explicitly configured.

Remote CRUD, offline outbox processing, conflict resolution, and cross-device
synchronization are not yet connected. All habit, goal, journal, and finance
records continue to be read from and written to Room only.

## Reminders

Habit reminders are scheduled locally using Android `AlarmManager` with
`setAndAllowWhileIdle`. Scheduling uses the habit schedule and time zone; enabled
reminders are restored after app startup, reboot, and time-zone changes. The app
creates a notification channel and checks notification availability. Android 13
and newer require notification permission. Android may defer inexact alarms, so
delivery is not guaranteed at an exact minute.

## Tests and verification

Tests currently cover:

- Habit day-state and analytics rules, including schedule/rest-day behavior.
- Reminder schedule calculation.
- Habit repository persistence.
- Finance repository persistence, filtering, category deletion, and validation.
- Sensor cumulative-count deltas, reboot/reset and day-boundary behavior,
  source preference, Health Connect permission gates, and estimate calculations.
- Room persistence for daily activity, unique-date upserts, and switching between
  Health Connect and sensor totals without double counting.
- SQLite execution of the version 2 to 3 migration SQL and its default settings.
- INR amount formatting and parsing.

The following checks passed for the current implementation:

```shell
./gradlew :app:testDebugUnitTest \
  :app:connectedDebugAndroidTest \
  :app:lintDebug \
  :app:assembleDebug
```

The Activity dashboard and Health Connect permission handoff were also opened
on an Android emulator. The emulator contained no step records, so the verified
empty/synced-zero state was not presented as real activity data.

The account-auth integration was verified with:

```shell
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Current gaps and caveats

- There is no remote data sync or in-app cloud backup/restore.
- Backend authentication is connected, but local records are not synchronized
  with the backend yet. A Room migration for stable remote IDs, revisions, and
  an outbox is required before enabling data sync.
- There is no dedicated automated Room migration test for the version 1 → 2
  migration.
- The Figma board's full-resolution frames/layers have not been available for
  complete screen-by-screen visual comparison. The implemented UI follows the
  visible design direction, but pixel-perfect matching of every frame has not
  been verified.
- Exact-time reminder delivery cannot be promised because the current scheduler
  uses Android's inexact idle-friendly alarm API.

## Build

Open the project in Android Studio or build the debug app from the project root:

```shell
./gradlew :app:assembleDebug
```
