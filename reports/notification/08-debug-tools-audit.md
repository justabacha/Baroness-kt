# Debug Notification Tools in Release Build Audit Report

## 1. Verbatim Release `buildTypes` Block

From `app/build.gradle.kts`:

```kotlin
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
```

Key Findings:
- `isMinifyEnabled` is set to `false`. R8 / ProGuard code shrinking is **disabled** for release builds.
- `isShrinkResources` is omitted (defaults to `false`).

---

## 2. ProGuard & R8 Configuration

From `app/proguard-rules.pro`:
- The file contains 21 lines of default comments.
- Zero custom rules. No rules mention `BuildConfig`, `NotificationSettingsPage`, `NotificationDispatcher`, or `-keep`.
- Because `isMinifyEnabled = false`, ProGuard/R8 rules are not processed during release APK assembly.

---

## 3. Verbatim Current Debug Block

- **File Path**: `app/src/main/java/com/baroness/app/screens/settings/NotificationSettingsPage.kt`
- **Line Range**: Lines 326 to 457

```kotlin
            if (BuildConfig.DEBUG) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "DEBUG TOOLS",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Foreground (In-App Banner)",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            settingsScope.launch {
                                NotificationDispatcher.dispatch(
                                    context = context,
                                    data = NotificationData(
                                        title = "Phesty",
                                        body = "Chat 1",
                                        featureType = "chat",
                                        messageId = "m1"
                                    ),
                                    category = NotificationCategory.CHAT
                                )
                            }
                        }
                    ) {
                        Text("Chat 1", fontSize = 11.sp)
                    }

                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            settingsScope.launch {
                                NotificationDispatcher.dispatch(
                                    context = context,
                                    data = NotificationData(
                                        title = "Baroness",
                                        body = "Chat 2",
                                        featureType = "chat",
                                        messageId = "m2"
                                    ),
                                    category = NotificationCategory.CHAT
                                )
                            }
                        }
                    ) {
                        Text("Chat 2", fontSize = 11.sp)
                    }
                }

                Text(
                    "Background (5s Delay)",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                            settingsScope.launch {
                                delay(5000)
                                NotificationDispatcher.dispatch(
                                    context = context,
                                    data = NotificationData(
                                        title = "Phesty",
                                        body = "Delayed message from Phesty",
                                        featureType = "chat",
                                        route = "chat",
                                        messageId = "d1"
                                    ),
                                    category = NotificationCategory.CHAT
                                )
                            }
                        }
                    ) {
                        Text("Phesty Msg (5s)", fontSize = 11.sp)
                    }

                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                            settingsScope.launch {
                                delay(5000)
                                NotificationDispatcher.dispatch(
                                    context = context,
                                    data = NotificationData(
                                        title = "Friday",
                                        body = "Delayed AI Message",
                                        featureType = "friday",
                                        route = "friday",
                                        messageId = "f1"
                                    ),
                                    category = NotificationCategory.CHAT
                                )
                            }
                        }
                    ) {
                        Text("Friday Msg (5s)", fontSize = 11.sp)
                    }

                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                            settingsScope.launch {
                                delay(5000)
                                NotificationDispatcher.dispatch(
                                    context = context,
                                    data = NotificationData(
                                        title = "Wishlist",
                                        body = "Delayed Wishlist",
                                        featureType = "wishlist",
                                        messageId = "w1"
                                    ),
                                    category = NotificationCategory.WISHLIST
                                )
                            }
                        }
                    ) {
                        Text("Wishlist (5s)", fontSize = 11.sp)
                    }
                }
            }
```

---

## 4. `BuildConfig.DEBUG` Occurrences in `app/src/main`

| File | Line | Purpose | Guard Target | Verdict |
| :--- | :--- | :--- | :--- | :--- |
| `app/src/main/java/com/baroness/app/screens/settings/NotificationSettingsPage.kt` | 326 | Guards UI rendering | "DEBUG TOOLS" section & test buttons | **Gated** (shipped, unreachable) |

*Note*: No other occurrence of `BuildConfig.DEBUG` exists across the entire `app/src/main` tree.

---

## 5. Gradle Customization & Source Sets

- **Gradle `buildConfigField`**:
  - `buildConfigField("String", "GROQ_API_KEY", ...)`
  - `buildConfigField("String", "GROQ_API_KEY_1", ...)`
  - No custom `DEBUG` field overrides or custom `BuildConfig` generator settings.
- **Source Sets**:
  - `src/main/` contains all production code.
  - `src/androidTest/` contains instrumentation test code.
  - `src/debug/` and `src/release/` directories **do not exist**.

---

## 6. One-Line Answer

In a release APK, the debug notification tools are **present but unreachable**.

*(Explanation: Because `isMinifyEnabled = false`, R8 code shrinking does not run during release builds to remove dead classes/methods. However, at runtime `BuildConfig.DEBUG` evaluates to `false`, so the `if` block condition is never satisfied, rendering the composables completely unreachable and uncomposed).*

---

## 7. Manual Verification Checklist for Phesty

1. **Verify Release Build Absence**:
   - Build a release APK (`./gradlew :app:assembleRelease`).
   - Install the release APK on a device.
   - Navigate to `Settings -> Notifications`.
   - Scroll to the bottom of the page below "CONFIGURE IN ANDROID SETTINGS".
   - Confirm that "DEBUG TOOLS", "Foreground (In-App Banner)", "Background (5s Delay)", and all test buttons (`Chat 1`, `Chat 2`, `Phesty Msg (5s)`, `Friday Msg (5s)`, `Wishlist (5s)`) are **completely hidden** from the UI.
2. **Verify Debug Build Presence**:
   - Install a debug APK (`./gradlew :app:assembleDebug`).
   - Navigate to `Settings -> Notifications`.
   - Confirm that the "DEBUG TOOLS" section and all test buttons **appear** at the bottom of the page and remain fully operational.
