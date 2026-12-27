package com.flowstate.focus.domain.groups

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 1.9.9 Recent activity: what a member just finished, shared with every group they are in
 * (groups/{gid}/activity/{id}). Kinds are stored by name; an unknown name from a newer app is skipped.
 */
enum class ActivityKind(val label: String) {
    SESSION("Focus session"),
    TASK("Task done"),
    SYLLABUS("Syllabus"),
    REVISION("Revision");

    companion object {
        fun fromName(name: String?): ActivityKind? = entries.firstOrNull { it.name == name }
    }
}

/** One finished thing in the feed. [focusMs] is null when nothing was focused on it. */
data class GroupActivity(
    val id: String,
    val uid: String,
    val name: String,
    val avatarId: String,
    val kind: ActivityKind,
    val title: String,
    val detail: String,
    val focusMs: Long?,
    val at: Long,
)

/**
 * Something this user just finished, as the screen or the timer reported it. [focusMs] null means
 * "work it out": the total of this user's focus sessions whose subject is [title] (the Syllabus
 * "Focus on this" button fills the chapter in as the subject).
 */
data class ActivityEvent(val kind: ActivityKind, val title: String, val detail: String = "", val focusMs: Long? = null)

/**
 * Process-wide hand-off from the timer, Tasks and Syllabus to [com.flowstate.focus.data.groups.GroupsRepository],
 * which posts each event to the signed-in user's groups. A plain bus so TimerEngine (which GroupsRepository
 * already depends on) needs no reference back to it.
 */
object ActivityEvents {
    private val _events = MutableSharedFlow<ActivityEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ActivityEvent> = _events.asSharedFlow()

    fun post(event: ActivityEvent) {
        val title = event.title.replace(Regex("\\s+"), " ").trim().take(TITLE_MAX)
        if (title.isEmpty() && event.kind != ActivityKind.SESSION) return
        _events.tryEmit(event.copy(title = title, detail = event.detail.trim().take(DETAIL_MAX)))
    }

    const val TITLE_MAX = 80
    const val DETAIL_MAX = 60
    /** The feed shows the newest this many per group. */
    const val FEED_SIZE = 40
    /** Sessions shorter than this are not worth announcing. */
    const val MIN_SESSION_MS = 60_000L
}
