package com.baroness.app.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.baroness.app.repository.SettingsRepository
import com.baroness.app.ui.theme.AppFonts
import com.baroness.app.viewmodels.SettingsViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsPage(
    navController: NavController,
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val inAppBannersEnabled by settingsViewModel.inAppBannersEnabled.collectAsStateWithLifecycle()
    val notificationSettings = remember(context) { SettingsRepository(context) }
    val settingsScope = rememberCoroutineScope()
    val masterNotificationsEnabled by notificationSettings.getMasterNotificationsEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val chatNotificationsEnabled by notificationSettings.getChatNotificationsEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val wishlistNotificationsEnabled by notificationSettings.getWishlistNotificationsEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val alarmsNotificationsEnabled by notificationSettings.getAlarmsNotificationsEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val generalNotificationsEnabled by notificationSettings.getGeneralNotificationsEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)

    val accentColor = MaterialTheme.colorScheme.primary
    val cardBorder = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "NOTIFICATIONS",
                        color = Color.White,
                        fontFamily = AppFonts.Gamaamli,
                        fontWeight = FontWeight.Normal,
                        fontSize = 20.sp,
                        letterSpacing = 1.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.05f)
                ),
                border = cardBorder
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "NOTIFICATIONS",
                        color = Color.White,
                        fontFamily = AppFonts.PlayfairDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = 0.5.sp
                    )

                    NotificationToggleRow(
                        title = "Master Notifications",
                        subtitle = "Enable or disable all alerts",
                        checked = masterNotificationsEnabled,
                        onCheckedChange = { isEnabled ->
                            settingsScope.launch { notificationSettings.saveMasterNotificationsEnabled(isEnabled) }
                        }
                    )
                    NotificationToggleRow(
                        title = "Chat & Friday",
                        subtitle = "Messages and Friday notifications",
                        checked = chatNotificationsEnabled,
                        enabled = masterNotificationsEnabled,
                        onCheckedChange = { isEnabled ->
                            settingsScope.launch { notificationSettings.saveChatNotificationsEnabled(isEnabled) }
                        }
                    )
                    NotificationToggleRow(
                        title = "Wishlist",
                        subtitle = "New wishes from others",
                        checked = wishlistNotificationsEnabled,
                        enabled = masterNotificationsEnabled,
                        onCheckedChange = { isEnabled ->
                            settingsScope.launch { notificationSettings.saveWishlistNotificationsEnabled(isEnabled) }
                        }
                    )
                    NotificationToggleRow(
                        title = "Alarms & Reminders",
                        subtitle = "Alarm and timer notifications",
                        checked = alarmsNotificationsEnabled,
                        enabled = masterNotificationsEnabled,
                        onCheckedChange = { isEnabled ->
                            settingsScope.launch { notificationSettings.saveAlarmsNotificationsEnabled(isEnabled) }
                        }
                    )
                    NotificationToggleRow(
                        title = "System & General",
                        subtitle = "Other app notifications",
                        checked = generalNotificationsEnabled,
                        enabled = masterNotificationsEnabled,
                        onCheckedChange = { isEnabled ->
                            settingsScope.launch { notificationSettings.saveGeneralNotificationsEnabled(isEnabled) }
                        }
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "In-App Banner Overlays",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Show animated banner alerts at the top of the screen while using the app.",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = inAppBannersEnabled,
                            onCheckedChange = { enabled ->
                                settingsViewModel.setInAppBannersEnabled(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = accentColor,
                                uncheckedThumbColor = Color.Gray,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.1f),
                                uncheckedBorderColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }

            // Section 2: Android System Notifications
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.05f)
                ),
                border = cardBorder
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "SYSTEM SETTINGS",
                        color = Color.White,
                        fontFamily = AppFonts.PlayfairDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = 0.5.sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Android System Notifications",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Configure notification channels, system sounds, vibration, and lockscreen previews in Android System Settings.",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent().apply {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                } else {
                                    action = "android.settings.ACTION_APPLICATION_DETAILS_SETTINGS"
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "Unable to open Notification Settings", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CONFIGURE IN ANDROID SETTINGS",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 0.5.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val accentColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.45f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = if (enabled) 0.65f else 0.3f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = Color.Gray,
                uncheckedTrackColor = Color.White.copy(alpha = 0.1f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.3f),
                disabledCheckedThumbColor = Color.Gray,
                disabledCheckedTrackColor = Color.White.copy(alpha = 0.18f),
                disabledUncheckedThumbColor = Color.DarkGray,
                disabledUncheckedTrackColor = Color.White.copy(alpha = 0.08f),
                disabledUncheckedBorderColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}
