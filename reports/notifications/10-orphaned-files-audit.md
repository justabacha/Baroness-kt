# Orphaned Files from Notification Migration — Audit Report

## 1. Candidate Inventory

| Path | Symbol(s) | Status | Call Sites / References |
| :--- | :--- | :--- | :--- |
| `utils/NotificationCenter.kt` | `object NotificationCenter`<br>`fun setViewModel(...)`<br>`fun show(...)` | **Orphan Candidate** (Cluster) | `MainActivity.kt:110` (no-op setter); `show(...)` has **0 callers** |
| `viewmodels/NotificationViewModel.kt` | `class NotificationViewModel`<br>`val currentNotification`<br>`fun dismiss()` | **Live** | Used in `MainActivity.kt:82,109` and `InAppNotification.kt` |
| `viewmodels/NotificationViewModel.kt` | `@Deprecated fun showInAppNotification(...)` | **Orphan Candidate** (Cluster) | Only called by `NotificationCenter.kt:14` (**0 external callers**) |
| `repository/WishlistRepository.kt` | `@Deprecated fun setNotificationViewModel(...)` | **Orphan Candidate** (No-op) | `MainActivity.kt:111` (no-op deprecated setter; field never read) |
| `utils/NotificationDispatcher.kt` | `object NotificationDispatcher`<br>`enum class NotificationCategory`<br>`fun dispatch(...)` | **Live** | Called in `AlarmReceiver.kt:135`, `WishlistRepository.kt:551`, `FCMService.kt:63`, `NotificationSettingsPage.kt` |
| `utils/AppLifecycleTracker.kt` | `object AppLifecycleTracker`<br>`fun init()` | **Live** | `MainApplication.kt:40`, `NotificationDispatcher.kt:40` |
| `utils/NotificationManager.kt` | `class NotificationManager`<br>`fun showSystemNotification(...)` | **Live** | Used in `NotificationDispatcher.kt:39,46` |
| `components/notification/InAppNotification.kt` | `fun InAppNotification(...)` | **Live** | Rendered in `MainActivity.kt:371` |
| `components/TopWarningBanner.kt` | `fun TopWarningBanner(...)` | **Live** | Rendered in `ChatListScreen.kt:109`, `ChatRoomScreen.kt:372`, `WishlistScreen.kt:222` |
| `receiver/AlarmReceiver.kt` | `class AlarmReceiver` | **Live** | Declared in `AndroidManifest.xml`, dispatched via `BaronessClockManager` |
| `services/FCMService.kt` | `class FCMService` | **Live** | Declared in `AndroidManifest.xml` as FCM messaging service |
| `repository/SettingsRepository.kt` | Notification preferences methods | **Live** | Used by `NotificationDispatcher.kt` and `NotificationSettingsPage.kt` |
| `screens/settings/NotificationSettingsPage.kt` | `fun NotificationSettingsPage(...)` | **Live** | NavHost route `"settings/notification"` in `MainActivity.kt` |
| `MainApplication.kt` | `class MainApplication` | **Live** | Initializes `AppLifecycleTracker`, `NotificationManager` channels |
| `MainActivity.kt` | `class MainActivity` | **Live** (lines 110–111 are orphan callers) | Lines 110–111 call no-op setters `NotificationCenter` and `WishlistRepository` |

---

## 2. Ambiguous & Cluster Analysis

### Cluster A: Legacy Direct-Injection Notification Shim Cluster
- **Members**:
  1. `utils/NotificationCenter.kt` (`object NotificationCenter`, `fun setViewModel`, `fun show`)
  2. `viewmodels/NotificationViewModel.kt` (`@Deprecated fun showInAppNotification`)
  3. `repository/WishlistRepository.kt` (`@Deprecated fun setNotificationViewModel`, `private var notificationViewModel`)
  4. `MainActivity.kt` lines 110–111 (`LaunchedEffect(Unit)` calling the two deprecated setters)

- **Cluster Findings**:
  - `NotificationCenter.show(...)` has **zero callers** across the entire application.
  - `NotificationViewModel.showInAppNotification(...)` is marked `@Deprecated` and is **only called by `NotificationCenter.show(...)`**.
  - `WishlistRepository.setNotificationViewModel(...)` stores `viewModel` in `private var notificationViewModel`, which is **never read or called anywhere** in `WishlistRepository.kt` (all wishlist notifications are dispatched via `NotificationDispatcher.dispatch(...)`).
  - `MainActivity.kt` lines 110–111 invoke both deprecated setters during initial launch, passing `notificationViewModel` into methods that perform zero runtime work.

- **Verdict**: This entire cluster is a dead compatibility shim. Removing `NotificationCenter.kt`, removing `showInAppNotification` from `NotificationViewModel.kt`, removing `setNotificationViewModel` and its backing field from `WishlistRepository.kt`, and deleting lines 110–111 in `MainActivity.kt` leaves the repository 100% consistent and functioning without runtime regression.

---

## 3. Dynamic Reference Checks

| Check Target | Type | Result | Evidence / Details |
| :--- | :--- | :--- | :--- |
| `AndroidManifest.xml` | Manifest Registration | **Pass** | `FCMService`, `AlarmReceiver`, `NotificationActionReceiver` registered; no orphan candidates listed |
| String Navigation Routes | NavHost Graph | **Pass** | `"settings/notification"` routes to `NotificationSettingsPage`; no orphan candidates in routes |
| Broadcast Actions | Intent Filter | **Pass** | `ACTION_DISMISS`, `ACTION_SNOOZE`, `ACTION_REPLY`, `ACTION_MARK_READ` registered for receivers |
| Reflection Lookups | `Class.forName` / Dynamic | **Pass** | Zero reflection calls referencing candidate symbols |
| ProGuard / R8 | `-keep` Rules | **Pass** | `proguard-rules.pro` contains default comments; no rules naming candidates |
| XML Resources | Layout / Drawable / String | **Pass** | Resources (`R.drawable.icon`, `R.drawable.ic_reply`, etc.) used by live code only |
| Compose Previews | `@Preview` Composable | **Pass** | No `@Preview` annotations reference orphan candidate symbols |

---

## 4. Deletion Candidate List

### 1. `utils/NotificationCenter.kt`
- **Label**: **Safe to delete (with cluster)**
- **Reason**: `object NotificationCenter` is only called by `MainActivity.kt:110` (setter) and `NotificationCenter.show` has 0 callers.

### 2. `repository/WishlistRepository.kt` (`setNotificationViewModel` & `notificationViewModel` field)
- **Label**: **Safe to trim (with cluster)**
- **Reason**: `@Deprecated fun setNotificationViewModel` stores a parameter into `private var notificationViewModel` which is never read or called.

### 3. `viewmodels/NotificationViewModel.kt` (`showInAppNotification` method)
- **Label**: **Safe to trim (with cluster)**
- **Reason**: `@Deprecated fun showInAppNotification` is only called by `NotificationCenter.show` (0 external callers).

### 4. `MainActivity.kt` (Lines 110–111)
- **Label**: **Safe to trim (with cluster)**
- **Reason**: Lines 110–111 call no-op deprecated setters:
  ```kotlin
  com.baroness.app.utils.NotificationCenter.setViewModel(notificationViewModel)
  WishlistRepository.getInstance(context).setNotificationViewModel(notificationViewModel)
  ```

### 5. Retain List (Keep Unchanged)
- `utils/NotificationDispatcher.kt` — **Keep** (Active central dispatcher).
- `utils/AppLifecycleTracker.kt` — **Keep** (Active foreground/background lifecycle tracker).
- `utils/NotificationManager.kt` — **Keep** (Active system notification channels and builder).
- `viewmodels/NotificationViewModel.kt` — **Keep** (Active ViewModel collecting `inAppBannerFlow`).
- `components/notification/InAppNotification.kt` — **Keep** (Active in-app banner composable).
- `components/TopWarningBanner.kt` — **Keep** (Active top warning banner composable).
- `receiver/AlarmReceiver.kt` — **Keep** (Active alarm broadcast receiver).
- `services/FCMService.kt` — **Keep** (Active Firebase messaging service).
- `screens/settings/NotificationSettingsPage.kt` — **Keep** (Active notification settings page).

---

## 5. Cleanup Requirements for Fix Phase

When deleting the orphan cluster in the implementation phase:

1. **Delete File**:
   - `app/src/main/java/com/baroness/app/utils/NotificationCenter.kt`
2. **Modify `MainActivity.kt`**:
   - Remove lines 110–111 inside `LaunchedEffect(Unit)` in `MainActivity.kt`.
   - Remove unused import `import com.baroness.app.utils.NotificationCenter` if present.
3. **Modify `WishlistRepository.kt`**:
   - Delete `private var notificationViewModel: NotificationViewModel? = null` (line 60).
   - Delete `fun setNotificationViewModel(...)` (lines 95–98).
   - Delete `import com.baroness.app.viewmodels.NotificationViewModel` (line 26).
4. **Modify `NotificationViewModel.kt`**:
   - Delete `@Deprecated fun showInAppNotification(...)` (lines 34–42).

---

## 6. Manual Verification Checklist for Phesty

1. **Clean Build**: Run `./gradlew :app:assembleDebug` and verify zero compilation errors.
2. **In-App Notification Test**:
   - Open app. Trigger an in-app banner (e.g. from Notification Settings debug tool or real-time event).
   - Confirm banner slides down and auto-dismisses after 5 seconds normally.
3. **Wishlist Sync Notification Test**:
   - Add a wish from peer persona.
   - Confirm in-app banner dispatches correctly via `NotificationDispatcher` without needing `NotificationCenter`.
