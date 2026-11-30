package com.flowstate.focus.ui.settings

import androidx.compose.ui.unit.sp
import com.flowstate.focus.ui.components.AutoSizeText
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.flowstate.focus.data.update.UpdateChecker
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowstate.focus.domain.CHECK_IN_CHOICES
import com.flowstate.focus.domain.checkInLabel
import com.flowstate.focus.domain.AppSettings
import com.flowstate.focus.domain.ThemeMode
import com.flowstate.focus.domain.GlassStyle
import com.flowstate.focus.domain.ChatEmojiStyle
import com.flowstate.focus.service.FocusBlockerService
import com.flowstate.focus.ui.components.Entrance
import com.flowstate.focus.ui.components.GlassCard
import com.flowstate.focus.ui.components.ScreenContainer
import com.flowstate.focus.ui.components.formatDuration
import com.flowstate.focus.ui.components.screenContentPadding
import com.flowstate.focus.ui.components.ScreenTopBar
import com.flowstate.focus.ui.components.TopBarSpec
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import com.flowstate.focus.ui.theme.AccentColors
import com.flowstate.focus.ui.update.ManualCheck
import com.flowstate.focus.ui.update.UpdateViewModel
import androidx.activity.ComponentActivity
import android.content.ContextWrapper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import com.flowstate.focus.ui.theme.SlateAccent
import com.flowstate.focus.ui.theme.SlatePalette
import androidx.compose.ui.graphics.Brush
import kotlin.math.roundToInt
import android.provider.Settings as AndroidSettings

private fun isBlockerEnabled(context: Context): Boolean {
    val enabled = AndroidSettings.Secure.getString(context.contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val expected = ComponentName(context, FocusBlockerService::class.java).flattenToString()
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onOpenBlockedApps: () -> Unit, onOpenWeekSessions: () -> Unit = {}, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var blockerOn by remember { mutableStateOf(isBlockerEnabled(context)) }
    var overlayAllowed by remember { mutableStateOf(com.flowstate.focus.service.FloatingTimerOverlay.canDraw(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        blockerOn = isBlockerEnabled(context)
        overlayAllowed = com.flowstate.focus.service.FloatingTimerOverlay.canDraw(context)
    }
    var showDisclosure by rememberSaveable { mutableStateOf(false) }
    // Android 13+ needs permission before any chat push can show.
    val chatPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.update { it.copy(chatNotifications = true) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.export(uri)
    }

    ScreenTopBar(TopBarSpec(key = "settings", title = "Settings", subtitle = "Appearance, timer and more", icon = Icons.Rounded.Settings))
    ScreenContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            item {
                Entrance(1) {
                    Group("Appearance") {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { i, mode ->
                                SegmentedButton(
                                    selected = s.themeMode == mode,
                                    onClick = { vm.update { it.copy(themeMode = mode) } },
                                    shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                                ) { AutoSizeText(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            ToggleRow("Dynamic color", "Use colors from your wallpaper", s.dynamicColor) { v -> vm.update { it.copy(dynamicColor = v) } }
                        }
                        if (!s.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            AutoSizeText("Accent color", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AccentColors.forEachIndexed { index, color ->
                                    val selected = s.accentIndex == index
                                    Box(
                                        Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (color == SlateAccent) Modifier.background(Brush.linearGradient(SlatePalette))
                                                else Modifier.background(color)
                                            )
                                            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            .semantics { contentDescription = if (color == SlateAccent) "Slate accent" else "Accent color ${index + 1}" }
                                            .selectable(selected = selected, role = Role.RadioButton, onClick = {
                                                vm.update { it.copy(accentIndex = index) }
                                            })
                                    )
                                }
                            }
                        }
                        ToggleRow("Glass UI", "See-through glass bars, cards and chat bubbles tinted with your theme colour. Off: plain solid surfaces", s.glassUi) { v -> vm.update { it.copy(glassUi = v) } }
                        if (s.glassUi) {
                            // Liquid: clear lens-like glass on the floating bars. Frosted: the blurred, milky look.
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                GlassStyleChoices.forEachIndexed { i, (style, label) ->
                                    SegmentedButton(
                                        selected = s.glassStyle == style,
                                        onClick = { vm.update { it.copy(glassStyle = style) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, GlassStyleChoices.size),
                                    ) { AutoSizeText(label) }
                                }
                            }
                        }
                        // 1.9.3: how emoji in group chat are drawn. Messages are always sent as ordinary emoji.
                        AutoSizeText("Chat emoji", style = MaterialTheme.typography.titleSmall)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            ChatEmojiChoices.forEachIndexed { i, (style, label) ->
                                SegmentedButton(
                                    selected = s.chatEmoji == style,
                                    onClick = { vm.update { it.copy(chatEmoji = style) } },
                                    shape = SegmentedButtonDefaults.itemShape(i, ChatEmojiChoices.size),
                                ) { AutoSizeText(label) }
                            }
                        }
                        Text(
                            if (s.chatEmoji == ChatEmojiStyle.FLUENT_3D) "Group chat shows emoji as Microsoft's 3D Fluent emoji, the same on every phone. The message box still uses your keyboard's emoji."
                            else "Group chat shows emoji in your phone's own style.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Entrance(2) {
                    Group("Timer") {
                        SliderRow("Focus length", s.focusMin, 5..90, "min") { v -> vm.update { it.copy(focusMin = v) } }
                        SliderRow("Short break", s.shortBreakMin, 1..30, "min") { v -> vm.update { it.copy(shortBreakMin = v) } }
                        SliderRow("Long break", s.longBreakMin, 5..60, "min") { v -> vm.update { it.copy(longBreakMin = v) } }
                        SliderRow("Rounds before long break", s.rounds, 2..8, "") { v -> vm.update { it.copy(rounds = v) } }
                        SliderRow("Countdown default", s.countdownMin, 5..180, "min") { v -> vm.update { it.copy(countdownMin = v) } }
                        // Up to 16 hours, in 15-minute steps.
                        SliderRow("Daily goal", s.dailyGoalMin, DAILY_GOAL_RANGE_MIN, "", step = 15, format = { formatDuration(it * 60_000L) }) { v -> vm.update { it.copy(dailyGoalMin = v) } }
                        ToggleRow("Keep screen on", "While a session is running", s.keepScreenOn) { v -> vm.update { it.copy(keepScreenOn = v) } }
                    }
                }
            }

            item {
                Entrance(3) {
                    Group("Focus mode") {
                        ToggleRow("Strict mode by default", "Locks each session until it ends", s.strictByDefault) { v -> vm.update { it.copy(strictByDefault = v) } }
                        ToggleRow("Focus Guard", "Nudge me if I leave for another app", s.focusGuard) { v -> vm.update { it.copy(focusGuard = v) } }
                        ToggleRow(
                            "Check-in",
                            "Ask \"Still focusing?\" every ${checkInLabel(s.checkInMinutes)} and pause if I don't answer within 2 minutes",
                            s.inactivityCheck,
                        ) { v -> vm.update { it.copy(inactivityCheck = v) } }
                        if (s.inactivityCheck) {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                CHECK_IN_CHOICES.forEachIndexed { i, minutes ->
                                    SegmentedButton(
                                        selected = s.checkInMinutes == minutes,
                                        onClick = { vm.update { it.copy(checkInMinutes = minutes) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, CHECK_IN_CHOICES.size),
                                        icon = {},
                                    ) { AutoSizeText(checkInLabel(minutes), style = MaterialTheme.typography.labelMedium, minSize = 9.sp) }
                                }
                            }
                        }
                        LinkRow("Blocked apps", "${s.blockedPackages.size} selected", external = false, onClick = onOpenBlockedApps)
                        LinkRow(
                            "App blocking service",
                            if (blockerOn) "On" else "Off. Tap to set up",
                        ) { if (blockerOn) context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) else showDisclosure = true }
                        LinkRow("Keep the timer reliable", "Exempt Flowstate from battery optimization") {
                            context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                        ToggleRow(
                            "Floating timer",
                            "A timer tab on the edge of your home screen while a session runs. Tap it to pause, drag it to move",
                            s.floatingTimer,
                        ) { v ->
                            vm.update { it.copy(floatingTimer = v) }
                            if (v && !overlayAllowed) openOverlaySettings(context)
                        }
                        if (s.floatingTimer && !overlayAllowed) {
                            LinkRow("Allow the floating timer", "Turn on \"Display over other apps\" for Flowstate") { openOverlaySettings(context) }
                        }
                        if (Build.VERSION.SDK_INT >= 36) {
                            // OxygenOS / ColorOS 16 ship Live Alerts switched off for every third-party app.
                            LinkRow("Live Alerts", "Show the running timer in the status bar capsule and on the lock screen") {
                                val pkg = context.packageName
                                val promoted = Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS")
                                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, pkg)
                                    .setData(android.net.Uri.parse("package:$pkg"))
                                val fallback = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, pkg)
                                runCatching { context.startActivity(promoted) }.onFailure { runCatching { context.startActivity(fallback) } }
                            }
                        }
                    }
                }
            }

            item {
                Entrance(4) {
                    Group("Notifications") {
                        ToggleRow(
                            "Chat notifications",
                            "Pop up new group chat messages, even when Flowstate is closed",
                            s.chatNotifications,
                        ) { v ->
                            val needsPermission = v && Build.VERSION.SDK_INT >= 33 &&
                                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (needsPermission) chatPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            else vm.update { it.copy(chatNotifications = v) }
                        }
                    }
                }
            }

            item {
                Entrance(5) {
                    Group("Data") {
                        LinkRow("This week's sessions", "Monday to Sunday, newest first. Hold one to delete it", external = false, onClick = onOpenWeekSessions)
                        LinkRow("Export sessions", "Save your history as a CSV file") { exporter.launch("flowstate-sessions.csv") }
                        Text(
                            "Your data stays on this device. Android's automatic backup restores your settings and history when you set up a new phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Entrance(6) {
                    Group("About") {
                        UpdateRow()
                        LinkRow("Source code", "github.com/${UpdateChecker.OWNER}/${UpdateChecker.REPO}") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${UpdateChecker.OWNER}/${UpdateChecker.REPO}")))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text("Allow app blocking") },
            text = {
                Text(
                    "Flowstate uses Android's Accessibility Service to notice which app is open during a focus session, " +
                        "so it can send you back to your work. It only sees the name of the app that comes to the front. " +
                        "It does not read your screen, messages or passwords, and nothing leaves your device.\n\n" +
                        "On the next screen, find \"Flowstate focus blocker\" and turn it on."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDisclosure = false
                    context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { AutoSizeText("Open settings") }
            },
            dismissButton = { TextButton(onClick = { showDisclosure = false }) { AutoSizeText("Not now") } },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        AutoSizeText(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    }
}

private fun openOverlaySettings(context: android.content.Context) {
    val pkg = android.net.Uri.parse("package:${context.packageName}")
    runCatching { context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) }
        .onFailure { runCatching { context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION)) } }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            AutoSizeText(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, external: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            AutoSizeText(title, style = MaterialTheme.typography.titleSmall)
            // A web address has no spaces to wrap at, so it would split mid-word: keep it on one line and shrink it to fit.
            AutoSizeText(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minSize = 9.sp)
        }
        // 1.7.2: screens inside the app get a chevron; "Opens in your browser" was read out for them too.
        if (external) Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Opens outside Flowstate", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * "Check for updates": asks GitHub for the latest release. A newer one opens the same update card as
 * the launch check (it uses the activity's [UpdateViewModel], so there is only ever one card).
 */
@Composable
private fun UpdateRow() {
    val activity = LocalContext.current.findActivity() ?: return
    val updates: UpdateViewModel = hiltViewModel(viewModelStoreOwner = activity)
    val manual by updates.manual.collectAsStateWithLifecycle()
    val subtitle = when (val m = manual) {
        ManualCheck.Idle -> "Version ${updates.currentVersion}"
        ManualCheck.Checking -> "Checking GitHub…"
        is ManualCheck.UpToDate -> "You're on the latest version (${m.version})"
        ManualCheck.Failed -> "Couldn't reach GitHub. Check your connection and try again"
    }
    // Stacked, not side by side: next to the button the status text was squeezed so narrow that
    // words broke in the middle ("Ver-sion", "lat-est").
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth()) {
            AutoSizeText("App updates", style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (manual == ManualCheck.Checking) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        } else {
            FilledTonalButton(onClick = updates::checkNow) {
                Text("Check for updates", maxLines = 1, softWrap = false)
            }
        }
    }
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The two looks offered under Glass UI, in the order shown. */
private val GlassStyleChoices = listOf(GlassStyle.LIQUID to "Liquid glass UI", GlassStyle.FROSTED to "Frosted glass UI")

/** 1.9.3: the two emoji looks offered for group chat, in the order shown. */
private val ChatEmojiChoices = listOf(ChatEmojiStyle.FLUENT_3D to "Fluent 3D", ChatEmojiStyle.SYSTEM to "System")

/** Daily focus goal limits in minutes: 15 minutes to 16 hours. */
private val DAILY_GOAL_RANGE_MIN = 15..960

/**
 * Keeps the thumb position local while dragging and writes to DataStore once, when the finger lifts.
 * A [step] above 1 snaps the slider to multiples of it; [format] overrides the "value suffix" label.
 */
@Composable
private fun SliderRow(
    title: String,
    value: Int,
    range: IntRange,
    suffix: String,
    step: Int = 1,
    format: ((Int) -> String)? = null,
    onCommit: (Int) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value.coerceIn(range).toFloat()) }
    val snapped = if (step > 1) ((local / step).roundToInt() * step).coerceIn(range) else local.roundToInt()
    Column {
        Row(Modifier.fillMaxWidth()) {
            AutoSizeText(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(format?.invoke(snapped) ?: "$snapped $suffix".trim(), style = MaterialTheme.typography.titleSmall)
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onCommit(snapped) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}
