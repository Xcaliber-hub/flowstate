package com.flowstate.focus.ui.groups

import com.flowstate.focus.ui.components.AutoSizeText
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowstate.focus.data.groups.GroupMember
import com.flowstate.focus.data.groups.GroupsState
import com.flowstate.focus.data.groups.standInText
import com.flowstate.focus.domain.AppSettings
import com.flowstate.focus.domain.Status
import com.flowstate.focus.domain.TimerState
import com.flowstate.focus.ui.components.GlassCard
import com.flowstate.focus.ui.components.ScreenContainer
import com.flowstate.focus.ui.components.screenContentPadding
import com.flowstate.focus.ui.components.ScreenTopBar
import com.flowstate.focus.ui.components.TopBarSpec
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.Icons
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class AuthForm { SIGN_IN, SIGN_UP, RESET }

@Composable
fun GroupsScreen(settings: AppSettings, onOpenFocus: () -> Unit, onOpenChat: () -> Unit = {}, vm: GroupsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val chat by vm.chat.collectAsStateWithLifecycle()
    var form by rememberSaveable { mutableStateOf(AuthForm.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var groupName by rememberSaveable { mutableStateOf("") }
    var joinCode by rememberSaveable { mutableStateOf("") }
    var profileName by rememberSaveable { mutableStateOf("") }
    var profileAvatar by rememberSaveable { mutableStateOf("") }
    var profileSaveVersion by rememberSaveable { mutableLongStateOf(0L) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var profileMemberUid by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(state.user?.uid) { if (state.user != null) password = "" }
    LaunchedEffect(state.profileSaveVersion) {
        if (dialog == "profile" && state.profileSaveVersion > profileSaveVersion) dialog = ""
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val timer by vm.timer.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) { lifecycleOwner.lifecycle.repeatOnLifecycle(STARTED) { while (true) { now = System.currentTimeMillis(); delay(1_000) } } }

    ScreenTopBar(TopBarSpec(key = "groups", title = "Groups", subtitle = state.selectedGroup?.name ?: "Focus together", icon = Icons.Rounded.Groups))
    ScreenContainer {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = screenContentPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!state.configured) {
                item { GlassCard(Modifier.fillMaxWidth()) {
                    AutoSizeText("Groups are getting ready", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Sign-in and shared groups need Firebase setup by the app developer. No demo accounts or sample group data are shown.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
            } else if (state.user == null) {
                item { AuthCard(state, form, { form = it; vm.clearError() }, name, { name = it }, email, { email = it }, password, { password = it }, showPassword, { showPassword = it }, { when (form) {
                    AuthForm.SIGN_IN -> vm.signIn(email, password)
                    AuthForm.SIGN_UP -> vm.signUp(name, email, password)
                    AuthForm.RESET -> vm.resetPassword(email)
                } }) }
            } else {
                item { ProfileCard(state, onEdit = { vm.clearError(); profileSaveVersion = state.profileSaveVersion; profileName = state.user?.name.orEmpty(); profileAvatar = state.user?.avatarId.orEmpty(); dialog = "profile" }, onSignOut = { dialog = "signout" }) }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        AutoSizeText("Your groups", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(10.dp))
                        if (state.groups.isEmpty()) Text("Create a group or join one with an invite code.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.groups.forEach { group -> FilterChip(selected = state.selectedGroup?.id == group.id, onClick = { vm.selectGroup(group.id) }, label = { Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(enabled = !state.busy, onClick = { groupName = ""; dialog = "create" }) { AutoSizeText("Create") }
                            OutlinedButton(enabled = !state.busy, onClick = { joinCode = ""; dialog = "join" }) { AutoSizeText("Join") }
                        }
                    }
                }
                state.selectedGroup?.let { group ->
                    item { GroupHeader(group.name, group.memberIds.size,
                        chatAvatars = state.members.filter { it.uid != state.user?.uid }.ifEmpty { state.members }.take(4),
                        unread = group.id in chat.unreadGroups, unreadCount = chat.unreadCounts[group.id] ?: 0,
                        preview = chat.lastMessages[group.id]?.let { m -> (if (m.uid == state.user?.uid) "You" else m.name) + ": " + m.standInText() },
                        onChat = onOpenChat) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join ${group.name} on Flowstate with code: ${group.id}")
                        context.startActivity(Intent.createChooser(send, "Invite friends"))
                    } }
                    item { TabRow(selectedTabIndex = selectedTab) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { AutoSizeText("Leaderboard") })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { AutoSizeText("● Live (${state.members.count { isLiveFocusing(it, now) }})") })
                    } }
                    if (selectedTab == 0) item { WeeklyBoard(state, now, onMemberClick = { profileMemberUid = it }) }
                    else item { LiveRoom(state, now, vm, onOpenFocus, timer, onMemberClick = { profileMemberUid = it }) }
                    // 1.9.9: everyone's newly finished sessions, tasks, syllabus steps and revisions.
                    item(key = "recent_activity") {
                        RecentActivityCard(state.activity, state.activityLoaded, selfUid = state.user?.uid, now = now,
                            onMemberClick = { profileMemberUid = it })
                    }
                    item {
                        val cs = MaterialTheme.colorScheme
                        val actionColors = ButtonDefaults.outlinedButtonColors(
                            containerColor = cs.surfaceContainerHigh,
                            contentColor = cs.onSurface,
                            disabledContainerColor = cs.surfaceContainerHigh,
                            disabledContentColor = cs.onSurface.copy(alpha = 0.38f),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join ${group.name} on Flowstate with code: ${group.id}")
                                context.startActivity(Intent.createChooser(send, "Share group invite"))
                            }, modifier = Modifier.weight(1f), colors = actionColors,
                                border = BorderStroke(1.dp, cs.outline)) { AutoSizeText("Share invite") }
                            OutlinedButton(enabled = !state.busy, onClick = { dialog = "leave" },
                                modifier = Modifier.weight(1f), colors = actionColors,
                                border = BorderStroke(1.dp, cs.outline.copy(alpha = if (state.busy) 0.38f else 1f))) { AutoSizeText("Leave group") }
                        }
                    }
                }
            }
            if (state.loading || state.busy) item { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            state.notice?.let { notice -> item { GlassCard(Modifier.fillMaxWidth()) {
                Text(notice, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = vm::clearError) { AutoSizeText("Dismiss") }
            } } }
            state.error?.let { error -> item { GlassCard(Modifier.fillMaxWidth()) {
                AutoSizeText("Couldn't complete that", style = MaterialTheme.typography.titleMedium)
                Text(error, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = vm::clearError) { AutoSizeText("Dismiss") }
            } } }
        }
    }

    profileMemberUid?.let { uid ->
        val ranked = rankedMembers(state.members)
        val index = ranked.indexOfFirst { it.uid == uid }
        val groupId = state.selectedGroup?.id
        if (index >= 0) MemberProfileSheet(
            ranked[index], rank = index + 1, onDismiss = { profileMemberUid = null },
            canSendEmoji = groupId != null && uid != state.user?.uid,
            onSendEmoji = { emoji -> if (groupId != null) vm.sendEmoji(groupId, uid, emoji) },
            isAdmin = state.selectedGroup?.adminUid == uid,
            // Only the admin sees "Remove from group", and never on their own profile.
            canRemove = state.user?.uid != null && state.selectedGroup?.adminUid == state.user?.uid && uid != state.user?.uid,
            onRemove = { vm.removeMember(uid); profileMemberUid = null },
        )
        else LaunchedEffect(uid) { profileMemberUid = null }
    }

    when (dialog) {
        "profile" -> AlertDialog(onDismissRequest = { if (!state.profileSaving) dialog = "" }, title = { Text("Edit profile") }, text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ProfileAvatar(profileName, profileAvatar, 64) }
                OutlinedTextField(profileName, { profileName = it }, label = { Text("Name") }, singleLine = true,
                    enabled = !state.busy, isError = profileName.trim().length > 40,
                    supportingText = { Text("${profileName.trim().length}/40 characters") })
                PresetAvatarPicker(profileName, profileAvatar, !state.busy) { profileAvatar = it }
                Text("Your avatar is shared across your group profiles.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.profileSaving) Text("Saving profile and syncing groups…", style = MaterialTheme.typography.bodySmall)
                state.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }, confirmButton = { TextButton(enabled = !state.busy && profileName.trim().isNotEmpty() && profileName.trim().length <= 40, onClick = { vm.updateProfile(profileName, profileAvatar) }) { AutoSizeText(if (state.profileSaving) "Saving…" else "Save") } }, dismissButton = { TextButton(enabled = !state.profileSaving, onClick = { dialog = "" }) { AutoSizeText("Cancel") } })
        "create" -> TextEntryDialog("Create a group", "Group name", groupName, { groupName = it }, { vm.createGroup(groupName); dialog = "" }, state.busy) { dialog = "" }
        "join" -> TextEntryDialog("Join a group", "Invite code", joinCode, { joinCode = it }, { vm.joinGroup(joinCode); dialog = "" }, state.busy) { dialog = "" }
        "leave" -> ConfirmDialog("Leave ${state.selectedGroup?.name.orEmpty()}?", "You can rejoin later with an invite code.", { vm.leaveGroup(); dialog = "" }, busy = state.busy) { dialog = "" }
        "signout" -> ConfirmDialog("Sign out?", "You'll need to sign in again to see your groups.", { password = ""; vm.signOut(); dialog = "" }, busy = state.busy) { dialog = "" }
    }
}

@Composable
private fun GroupHeader(name: String, members: Int, chatAvatars: List<GroupMember>, unread: Boolean, unreadCount: Int, preview: String?, onChat: () -> Unit, invite: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = invite) { AutoSizeText("Invite friends") }
        Spacer(Modifier.height(8.dp))
        Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("$members members · Private", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        ChatPill(chatAvatars, unread, unreadCount, preview, onChat)
    }
}

@Composable
private fun AuthCard(state: GroupsState, form: AuthForm, changeForm: (AuthForm) -> Unit, name: String, setName: (String) -> Unit, email: String, setEmail: (String) -> Unit, password: String, setPassword: (String) -> Unit, showPassword: Boolean, setShowPassword: (Boolean) -> Unit, submit: () -> Unit) {
    val validEmail = email.trim().matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
    val passwordValid = if (form == AuthForm.SIGN_UP) password.length >= 8 else password.isNotEmpty()
    GlassCard(Modifier.fillMaxWidth()) {
        Text(if (form == AuthForm.SIGN_UP) "Create your account" else if (form == AuthForm.RESET) "Reset password" else "Sign in to your groups", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp)); Text("Focus together, without changing how your personal timer works.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        if (form == AuthForm.SIGN_UP) OutlinedTextField(name, setName, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        OutlinedTextField(email, setEmail, Modifier.fillMaxWidth(), label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
        if (form != AuthForm.RESET) {
            OutlinedTextField(password, setPassword, Modifier.fillMaxWidth(), label = { Text("Password") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { TextButton(onClick = { setShowPassword(!showPassword) }) { AutoSizeText(if (showPassword) "Hide" else "Show") } }, singleLine = true)
            if (!passwordValid && password.isNotEmpty()) Text("Use at least 8 characters.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = submit, enabled = !state.busy && validEmail && (form == AuthForm.RESET || (passwordValid && (form != AuthForm.SIGN_UP || name.isNotBlank()))), modifier = Modifier.fillMaxWidth()) { Text(if (form == AuthForm.SIGN_UP) "Create account" else if (form == AuthForm.RESET) "Send reset email" else "Sign in") }
        if (form == AuthForm.SIGN_IN) TextButton(onClick = { changeForm(AuthForm.RESET) }) { AutoSizeText("Forgot password?") }
        TextButton(onClick = { changeForm(if (form == AuthForm.SIGN_UP) AuthForm.SIGN_IN else AuthForm.SIGN_UP) }) { Text(if (form == AuthForm.SIGN_UP) "Already have an account? Sign in" else "New here? Create an account") }
        if (form == AuthForm.RESET) TextButton(onClick = { changeForm(AuthForm.SIGN_IN) }) { AutoSizeText("Back to sign in") }
    }
}

@Composable
private fun ProfileCard(state: GroupsState, onEdit: () -> Unit, onSignOut: () -> Unit) {
    val user = state.user ?: return
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(user.name, user.avatarId, 56)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(user.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Group profile", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onEdit, enabled = !state.busy) { AutoSizeText("Edit") }
        }
        TextButton(enabled = !state.busy, onClick = onSignOut) { AutoSizeText("Sign out") }
    }
}

@Composable
private fun LiveRoom(state: GroupsState, now: Long, vm: GroupsViewModel, onOpenFocus: () -> Unit, timer: TimerState, onMemberClick: (String) -> Unit) {
    val group = state.selectedGroup ?: return
    val context = LocalContext.current
    val uid = state.user?.uid
    // A paused focus block still counts as focusing; it just shows "Paused" under the clock.
    val locallyActive = uid != null && timer.isFocusInProgress
    val own = if (locallyActive) state.members.firstOrNull { it.uid == uid }?.copy(live = timer, updatedAt = now, name = state.user?.name.orEmpty(), avatarId = state.user?.avatarId.orEmpty())
        ?: state.user?.let { user -> GroupMember(user.uid, user.name, 0L, timer, now, avatarId = user.avatarId) } else null
    val members = state.members.filterNot { locallyActive && it.uid == uid }.let { if (own != null) it + own else it }
    val active = members.filter { isLiveFocusing(it, now) }
    val inactive = members.filterNot { isLiveFocusing(it, now) }
    GlassCard(Modifier.fillMaxWidth()) {
        AutoSizeText("Focusing now", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        // The first row reserves one of three slots for the invite action.
        val rows = listOf(active.take(2)) + active.drop(2).chunked(3)
        val slots = maxOf(1, rows.size)
        repeat(slots) { rowIndex ->
            val rowUsers = rows.getOrNull(rowIndex).orEmpty()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rowIndex == 0) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedButton(onClick = { val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join ${group.name} on Flowstate with code: ${group.id}"); context.startActivity(Intent.createChooser(send, "Invite friends")) }, modifier = Modifier.size(58.dp)) { AutoSizeText("+") }
                    Text("Invite a friend", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                rowUsers.forEach { member -> Column(Modifier.weight(1f).memberClick(member, onMemberClick), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileAvatar(member.name, member.avatarId, 58)
                    Text(member.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    val live = member.live!!
                    // elapsedAt freezes at pausedAt, so a paused member's clock stops where they paused.
                    Text(clock(live.elapsedAt(now)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (live.status == Status.PAUSED) Text("Paused", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                } }
                repeat(((if (rowIndex == 0) 2 else 3) - rowUsers.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (inactive.isNotEmpty()) {
            Spacer(Modifier.height(18.dp)); androidx.compose.material3.HorizontalDivider()
            Spacer(Modifier.height(12.dp)); Text("Not focusing", style = MaterialTheme.typography.titleMedium)
            inactive.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { member -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).memberClick(member, onMemberClick)) {
                        ProfileAvatar(member.name, member.avatarId, 44)
                        Text(member.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        // Today's focus total (IST day) instead of an Offline/Idle status. "—" means the
                        // member's app is too old to share it.
                        val today = member.todayFocusMs?.let(::duration) ?: "—"
                        Text(today, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { contentDescription = "Focused $today today" })
                    } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        // No second session while one is running or paused on this device.
        if (!timer.isFocusInProgress) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onOpenFocus, modifier = Modifier.fillMaxWidth()) { AutoSizeText("Start Focus") }
        }
    }
}

@Composable
private fun WeeklyBoard(state: GroupsState, now: Long, onMemberClick: (String) -> Unit) {
    val istZone = ZoneId.of("Asia/Kolkata")
    val todayIst = Instant.ofEpochMilli(now).atZone(istZone).toLocalDate()
    val monday = todayIst.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val dateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    val sorted = rankedMembers(state.members)
    GlassCard(Modifier.fillMaxWidth()) {
        AutoSizeText("This week", style = MaterialTheme.typography.titleLarge)
        Text("Monday–Sunday · IST · ${monday.format(dateFmt)} – ${monday.plusDays(6).format(dateFmt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (sorted.isEmpty()) { Spacer(Modifier.height(12.dp)); Text("No weekly focus totals yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val weekEnd = monday.plusDays(7).atStartOfDay(istZone).toInstant().toEpochMilli()
        Text("Week ends in ${duration((weekEnd - now).coerceAtLeast(0))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (sorted.isNotEmpty()) {
            StackedLeaderboard(sorted, selfUid = state.user?.uid, onMemberClick = onMemberClick, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

/**
 * Focusing now: a fresh presence (heartbeat within 90 s) with a focus block running or paused. The
 * live map's "status" field (RUNNING / PAUSED) is what carries the paused state.
 */
private fun isLiveFocusing(member: GroupMember, now: Long): Boolean =
    now - member.updatedAt <= 90_000L && member.live?.isFocusInProgress == true

/** Leaderboard order, shared by the board and the profile sheet's rank. */
private fun rankedMembers(members: List<GroupMember>): List<GroupMember> =
    members.sortedWith(compareByDescending<GroupMember> { it.weeklyFocusMs }.thenBy { it.name.lowercase(Locale.ROOT) }.thenBy { it.uid })

/** Tapping a member anywhere opens their profile sheet. */
private fun Modifier.memberClick(member: GroupMember, onClick: (String) -> Unit): Modifier =
    clickable(onClickLabel = "View ${member.name}'s profile") { onClick(member.uid) }

@Composable
private fun TextEntryDialog(title: String, label: String, value: String, update: (String) -> Unit, confirm: () -> Unit, busy: Boolean, dismiss: () -> Unit) = AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { OutlinedTextField(value, update, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }, confirmButton = { TextButton(onClick = confirm, enabled = value.isNotBlank() && !busy) { AutoSizeText("Continue") } }, dismissButton = { TextButton(onClick = dismiss) { AutoSizeText("Cancel") } })

@Composable
private fun ConfirmDialog(title: String, message: String, confirm: () -> Unit, busy: Boolean = false, dismiss: () -> Unit) = AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { Text(message) }, confirmButton = { TextButton(onClick = confirm, enabled = !busy) { AutoSizeText("Confirm") } }, dismissButton = { TextButton(onClick = dismiss) { AutoSizeText("Cancel") } })

private fun clock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1_000
    return "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, (seconds / 60) % 60, seconds % 60)
}

internal fun duration(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / 60_000
    val hours = minutes / 60
    return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
}
