
package com.scrollguard.app
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.scrollguard.app.ui.theme.ScrollGuardTheme
import android.content.Intent
import android.net.Uri
import android.provider.Settings
class MainActivity : ComponentActivity() {

    private var permissionRefreshCounter by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            ScrollGuardTheme {
                CommitmentScreen(permissionRefreshCounter)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshCounter++
    }
}

@Composable
fun CommitmentScreen(permissionRefreshCounter: Int = 0) {
    val context = LocalContext.current

    var accessibilityEnabled by remember {
        mutableStateOf(isScrollGuardAccessibilityEnabled(context))
    }
    var overlayPermissionGranted by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }

    LaunchedEffect(permissionRefreshCounter) {
        accessibilityEnabled = isScrollGuardAccessibilityEnabled(context)
        overlayPermissionGranted = Settings.canDrawOverlays(context)
    }

    var activeCommitment by remember {
        mutableStateOf(CommitmentStorage.getActive(context))
    }

    var showConfirmation by remember {
        mutableStateOf(false)
    }

    var dailyLimit by remember {
        mutableFloatStateOf(20f)
    }

    var startHour by remember {
        mutableIntStateOf(11)
    }

    var endHour by remember {
        mutableIntStateOf(23)
    }

    if (activeCommitment != null) {
        ActiveCommitmentScreen(activeCommitment!!, permissionRefreshCounter)
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),

            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // App heading

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "ScrollGuard",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Make your commitment",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Take control of your short-form video consumption.",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Required permissions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            AccessibilitySetupCard(
                enabled = accessibilityEnabled,
                onEnableClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            OverlayPermissionCard(
                granted = overlayPermissionGranted,
                onEnableClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Daily video quota

            Text(
                text = "Daily video commitment",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "${dailyLimit.toInt()} videos",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Slider(
                value = dailyLimit,
                onValueChange = {
                    dailyLimit = it
                },
                valueRange = 5f..500f,
                steps = 98
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("5 videos", style = MaterialTheme.typography.labelSmall)
                Text("500 videos", style = MaterialTheme.typography.labelSmall)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Combined Instagram Reels + YouTube Shorts",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Allowed viewing hours

            Text(
                text = "Allowed viewing hours",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Start time slider

            Text(
                text = "Start time",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "%02d:00".format(startHour),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Slider(
                value = startHour.toFloat(),

                onValueChange = { newValue ->

                    startHour = newValue.toInt()

                    if (startHour >= endHour) {
                        endHour = (startHour + 1).coerceAtMost(24)
                    }
                },

                valueRange = 0f..22f,
                steps = 21
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("00:00", style = MaterialTheme.typography.labelSmall)
                Text("22:00", style = MaterialTheme.typography.labelSmall)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // End time slider

            Text(
                text = "End time",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "%02d:00".format(endHour),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Slider(
                value = endHour.toFloat(),

                onValueChange = { newValue ->
                    endHour = newValue.toInt()
                },

                valueRange = (startHour + 1).toFloat()..24f,
                steps = (23 - startHour).coerceAtLeast(0)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "%02d:00".format(startHour + 1),
                    style = MaterialTheme.typography.labelSmall
                )

                Text("24:00 (midnight)", style = MaterialTheme.typography.labelSmall)
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Commitment summary

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {

                Column(
                    modifier = Modifier.padding(20.dp)
                ) {

                    Text(
                        text = "Your commitment",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    CommitmentDetail(
                        label = "Daily video limit",
                        value = "${dailyLimit.toInt()} videos"
                    )

                    CommitmentDetail(
                        label = "Allowed from",
                        value = "%02d:00".format(startHour)
                    )

                    CommitmentDetail(
                        label = "Allowed until",
                        value = "%02d:00".format(endHour)
                    )

                    CommitmentDetail(
                        label = "Commitment period",
                        value = "30 days"
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider()

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Important",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Once you confirm, your daily quota and viewing hours will be locked for 30 days. You cannot edit or reset your commitment during this period.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Commit button

            Button(
                onClick = {
                    showConfirmation = true
                },
                enabled = accessibilityEnabled && overlayPermissionGranted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    text = "I COMMIT",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Choose carefully. Your commitment is your promise.",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showConfirmation) {

        AlertDialog(
            onDismissRequest = {
                showConfirmation = false
            },

            title = {
                Text("Confirm your commitment")
            },

            text = {
                Text(
                    "You are committing to:\n\n" +
                            "Daily quota: ${dailyLimit.toInt()} videos\n" +
                            "Allowed hours: %02d:00 - %02d:00\n\n".format(
                                startHour,
                                endHour
                            ) +
                            "Your settings will be locked for 30 days. " +
                            "You cannot edit or reset them during this period.\n\n" +
                            "Are you sure you want to commit?"
                )
            },

            confirmButton = {
                TextButton(
                    onClick = {

                        activeCommitment = CommitmentStorage.save(
                            context = context,
                            dailyLimit = dailyLimit.toInt(),
                            startHour = startHour,
                            endHour = endHour
                        )

                        showConfirmation = false
                    }
                ) {
                    Text("CONFIRM")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        showConfirmation = false
                    }
                ) {
                    Text("GO BACK")
                }
            }
        )
    }
}

@Composable
fun CommitmentDetail(
    label: String,
    value: String
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),

        horizontalArrangement = Arrangement.SpaceBetween
    ) {

        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun OverlayPermissionCard(
    granted: Boolean,
    onEnableClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Display over other apps",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (granted) {
                    "Enabled. The floating counter can appear over Instagram and YouTube."
                } else {
                    "Required to show your counter while using Instagram and YouTube. Enable display over other apps for ScrollGuard."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (granted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            Button(
                onClick = onEnableClick,
                enabled = !granted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (granted) "Floating Counter Permission Enabled" else "Enable Floating Counter")
            }
        }
    }
}

@Composable
private fun AccessibilitySetupCard(
    enabled: Boolean,
    onEnableClick: () -> Unit
) {
    var showDisclosure by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Accessibility service",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (enabled) {
                    "Enabled. ScrollGuard monitors only Instagram and YouTube to detect Reels and Shorts."
                } else {
                    "Required to detect Reels and Shorts, count transitions, and apply your limits. Review what the service can access before enabling it."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            Button(
                onClick = {
                    if (enabled) onEnableClick() else showDisclosure = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (enabled) "Open Accessibility Settings" else "Review and Enable Accessibility")
            }
        }
    }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text("How ScrollGuard uses accessibility access") },
            text = {
                Text(
                    "ScrollGuard reads accessibility labels and visible text in Instagram and YouTube " +
                            "to identify Reels and Shorts, count video transitions, and leave the viewer " +
                            "when your limit or viewing hours require it. Text may be processed briefly " +
                            "in memory to recognize a video, but screen text is not saved in app storage " +
                            "or sent over the network. Only your commitment settings and daily count are " +
                            "stored locally. You can cancel now or turn this service off in Android Settings."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisclosure = false
                        onEnableClick()
                    }
                ) {
                    Text("CONTINUE TO SETTINGS")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
}

private fun isScrollGuardAccessibilityEnabled(context: android.content.Context): Boolean {
    val expectedService = android.content.ComponentName(
        context,
        ReelDetectionService::class.java
    )
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ).orEmpty()

    return enabledServices.split(':').any { flattenedComponent ->
        android.content.ComponentName.unflattenFromString(flattenedComponent) == expectedService
    }
}

@Composable
fun ActiveCommitmentScreen(
    commitment: UserCommitment,
    permissionRefreshCounter: Int = 0
) {

    val dateFormat = remember {
        SimpleDateFormat(
            "dd MMM yyyy, HH:mm",
            Locale.getDefault()
        )
    }

    val context = LocalContext.current

    var overlayPermissionGranted by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var accessibilityEnabled by remember {
        mutableStateOf(isScrollGuardAccessibilityEnabled(context))
    }

    LaunchedEffect(permissionRefreshCounter) {
        overlayPermissionGranted = Settings.canDrawOverlays(context)
        accessibilityEnabled = isScrollGuardAccessibilityEnabled(context)
    }

    Scaffold { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "ScrollGuard",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!accessibilityEnabled || !overlayPermissionGranted) {
                Text(
                    text = "Required permissions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (!accessibilityEnabled) {
                    AccessibilitySetupCard(
                        enabled = false,
                        onEnableClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    )
                }

                if (!accessibilityEnabled && !overlayPermissionGranted) {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (!overlayPermissionGranted) {
                    OverlayPermissionCard(
                        granted = false,
                        onEnableClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }

            Text(
                text = "Commitment Active",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "${commitment.dailyLimit}",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold
            )

            Text("Videos allowed per day")

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                "Allowed hours: %02d:00 - %02d:00".format(
                    commitment.startHour,
                    commitment.endHour
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                "Committed on: ${
                    dateFormat.format(Date(commitment.committedAt))
                }"
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                "Commitment expires: ${
                    dateFormat.format(Date(commitment.expiresAt))
                }"
            )

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "Your commitment is locked. Stay disciplined!",
                style = MaterialTheme.typography.bodyMedium
            )

        }
    }
}

