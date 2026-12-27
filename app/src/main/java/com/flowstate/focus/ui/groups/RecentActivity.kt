package com.flowstate.focus.ui.groups

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstate.focus.domain.groups.ActivityKind
import com.flowstate.focus.domain.groups.GroupActivity
import com.flowstate.focus.ui.components.AutoSizeText
import com.flowstate.focus.ui.components.GlassCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 1.9.9 Recent activity, under the Leaderboard / Live tabs: every member's newly finished sessions, tasks,
 * syllabus steps and revisions, newest first, with who did it and how long they focused on it.
 */
@Composable
internal fun RecentActivityCard(
    items: List<GroupActivity>,
    loaded: Boolean,
    selfUid: String?,
    now: Long,
    onMemberClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    GlassCard(modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            AutoSizeText("Recent activity", style = MaterialTheme.typography.titleLarge)
        }
        Text("What everyone just finished", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        when {
            !loaded -> Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
            items.isEmpty() -> Text(
                "Nothing yet. Finished sessions, ticked tasks, syllabus steps and revisions from everyone in the group show up here.",
                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                val shown = if (expanded) items else items.take(COLLAPSED)
                shown.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
                    ActivityRow(item, mine = item.uid == selfUid, now = now, onMemberClick = onMemberClick)
                }
                if (items.size > COLLAPSED) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        AutoSizeText(if (expanded) "Show less" else "Show all ${items.size}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(item: GroupActivity, mine: Boolean, now: Long, onMemberClick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val who = if (mine) "You" else item.name
    val focus = item.focusMs?.let(::duration)
    val spoken = buildString {
        append(who).append(", ").append(item.kind.label).append(": ").append(item.title)
        if (item.detail.isNotBlank()) append(", ").append(item.detail)
        if (focus != null) append(", focused ").append(focus)
        append(", ").append(ago(item.at, now))
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "View ${item.name}'s profile") { onMemberClick(item.uid) }
            .padding(vertical = 10.dp).semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp)) {
            ProfileAvatar(item.name, item.avatarId, 40)
            // The kind as a small badge on the avatar.
            Box(
                Modifier.align(Alignment.BottomEnd).size(18.dp)
                    .clip(CircleShape).background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(item.kind.icon(), contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(12.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(who, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(" · ${ago(item.at, now)}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
            }
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(item.kind.label, item.detail).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (focus != null) {
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(focus, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.primary, maxLines = 1)
                Text("focused", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private fun ActivityKind.icon(): ImageVector = when (this) {
    ActivityKind.SESSION -> Icons.Rounded.Timer
    ActivityKind.TASK -> Icons.Rounded.TaskAlt
    ActivityKind.SYLLABUS -> Icons.AutoMirrored.Rounded.MenuBook
    ActivityKind.REVISION -> Icons.Rounded.AutoStories
}

/** "Just now", "12m ago", "3h ago", "Yesterday", "Mon", then "12 Dec". */
private fun ago(at: Long, now: Long): String {
    val ms = (now - at).coerceAtLeast(0L)
    val minutes = ms / 60_000L
    if (minutes < 1) return "Just now"
    if (minutes < 60) return "${minutes}m ago"
    val hours = minutes / 60
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
        days == 0L -> "${hours}h ago"
        days == 1L -> "Yesterday"
        days < 7L -> day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
        else -> day.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    }
}

private const val COLLAPSED = 8
