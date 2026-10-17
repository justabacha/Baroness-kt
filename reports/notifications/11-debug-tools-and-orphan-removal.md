# Debug Tools and Orphaned Shim Cluster Removal Implementation Record

> [!NOTE]
> **Report Numbering Note**: Report 09 was reserved for a standalone debug-tools removal fix that was subsequently merged directly into this implementation report. No report 09 exists by design.

---

## 1. Changes Made Per File

### 1.1 `app/src/main/java/com/baroness/app/screens/settings/NotificationSettingsPage.kt`

- **Block Removed**: Deleted the entire `if (BuildConfig.DEBUG) { ... }` block containing the "DEBUG TOOLS" section and all 5 test notification buttons.
- **Unused Imports Removed**:
  - `import com.baroness.app.BuildConfig` — unused after removing `BuildConfig.DEBUG`.
  - `import com.baroness.app.data.models.NotificationData` — unused after deleting test payload constructions.
  - `import com.baroness.app.utils.NotificationCategory` — unused after deleting category references.
  - `import com.baroness.app.utils.NotificationDispatcher` — unused after deleting debug dispatch calls.
  - `import kotlinx.coroutines.delay` — unused after deleting 5s delay test coroutines.
- **Retained Imports**:
  - `import android.widget.Toast` — retained because it is used in the `OutlinedButton` error handler when opening Android System Settings.

---

### 1.2 `app/src/main/java/com/baroness/app/utils/NotificationCenter.kt` [DELETED]

- **Action**: File deleted entirely.
- **Reason**: `object NotificationCenter` was a legacy direct-injection shim. `NotificationCenter.show(...)` had zero callers across the app, and `setViewModel(...)` was a no-op setter.

---

### 1.3 `app/src/main/java/com/baroness/app/MainActivity.kt`

- **Edits**: Removed the legacy no-op setter calls and empty `LaunchedEffect(Unit)` wrapper block.

**Before:**
```kotlin
                val currentNotification by notificationViewModel.currentNotification.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                val context = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) {
                    com.baroness.app.utils.NotificationCenter.setViewModel(notificationViewModel)
                    WishlistRepository.getInstance(context).setNotificationViewModel(notificationViewModel)
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
```

**After:**
```kotlin
                val currentNotification by notificationViewModel.currentNotification.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
```

- **Retained**: `notificationViewModel` is LIVE (used by `InAppNotification` overlay at line 371).

---

### 1.4 `app/src/main/java/com/baroness/app/repository/WishlistRepository.kt`

- **Edits**: Deleted `@Deprecated fun setNotificationViewModel(...)` and removed its unused import `import com.baroness.app.viewmodels.NotificationViewModel`.

**Before:**
```kotlin
    @Deprecated("Wishlist notifications are routed through NotificationDispatcher")
    @Suppress("UNUSED_PARAMETER")
    fun setNotificationViewModel(viewModel: NotificationViewModel) {
        // Retained for compatibility with MainActivity; no ViewModel is injected.
    }
```

**After**: Method and import deleted completely. All wishlist notifications remain routed via `NotificationDispatcher.dispatch(...)` at line 544.

---

### 1.5 `app/src/main/java/com/baroness/app/viewmodels/NotificationViewModel.kt`

- **Edits**: Deleted `@Deprecated fun showInAppNotification(...)`.

**Before:**
```kotlin
    @Deprecated("Route notifications through NotificationDispatcher")
    fun showInAppNotification(data: NotificationData) {
        viewModelScope.launch {
            val enabled = repository.getInAppBannersEnabledFlow().first()
            if (!enabled) return@launch

            queue.add(data)
            processQueue()
        }
    }
```

**After**: Method deleted completely. The class, `currentNotification`, `dismiss()`, and the `inAppBannerFlow` collector in `init { }` remain fully intact.

---

## 2. Verification Grep Results (Stage 3 Verbatim Output)

```
grep -rn "BuildConfig.DEBUG" app/src/main
-> No matches found

grep -rn "NotificationCenter" app/src/main app/src/androidTest
-> No matches found

grep -rn "showInAppNotification" app/src/main
-> No matches found

grep -rn "setNotificationViewModel" app/src/main
-> No matches found

grep -rn "NotificationDispatcher.dispatch" app/src/main
-> app/src/main/java/com/baroness/app/receiver/AlarmReceiver.kt:135: NotificationDispatcher.dispatch(
-> app/src/main/java/com/baroness/app/repository/WishlistRepository.kt:544: NotificationDispatcher.dispatch(
-> app/src/main/java/com/baroness/app/services/FCMService.kt:63: NotificationDispatcher.dispatch(
```

---

## 3. Preserved Test Payloads (For Future Test Harness Re-Creation)

For future reference or automated test harness creation, the deleted debug payloads are preserved below verbatim:

### Foreground In-App Banner Payloads:
- **Chat 1**:
  `NotificationData(title = "Phesty", body = "Chat 1", featureType = "chat", messageId = "m1")`, category: `NotificationCategory.CHAT`
- **Chat 2**:
  `NotificationData(title = "Baroness", body = "Chat 2", featureType = "chat", messageId = "m2")`, category: `NotificationCategory.CHAT`

### Background (5s Delay) Payloads:
- **Phesty Message (5s)**:
  `NotificationData(title = "Phesty", body = "Delayed message from Phesty", featureType = "chat", route = "chat", messageId = "d1")`, category: `NotificationCategory.CHAT`
- **Friday Message (5s)**:
  `NotificationData(title = "Friday", body = "Delayed AI Message", featureType = "friday", route = "friday", messageId = "f1")`, category: `NotificationCategory.CHAT`
- **Wishlist Notification (5s)**:
  `NotificationData(title = "Wishlist", body = "Delayed Wishlist", featureType = "wishlist", messageId = "w1")`, category: `NotificationCategory.WISHLIST`

---

## 4. Build Results Per Stage

| Stage | Task | Command | Result |
| :--- | :--- | :--- | :--- |
| **Stage 1** | Remove Debug Notification Tools | `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| **Stage 2** | Delete Cluster A (Legacy Shim) | `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| **Stage 3** | Verification Greps & Final Check | `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |

---

## 5. Manual Verification Checklist for Phesty

- [ ] Clean install of the debug build. Settings → Notifications: no "DEBUG TOOLS" section, no test buttons.
- [ ] In-app banner still appears for a real incoming wishlist/chat event while foregrounded, and auto-dismisses after ~5s.
- [ ] Background the app; trigger a real chat event from the other phone; confirm the notification still groups correctly (report-07 behavior intact).
- [ ] Build a release APK (`./gradlew :app:assembleRelease`), install, open Settings → Notifications. Confirm no debug section and no crash.
- [ ] `grep -rn "BuildConfig.DEBUG" app/src/main` returns nothing.
