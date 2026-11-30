package com.flowstate.focus.ui

import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.flowstate.focus.ui.components.TopBlur
import com.flowstate.focus.ui.components.blurSource
import com.flowstate.focus.ui.components.LocalBlurSource
import com.flowstate.focus.ui.components.BottomBlur
import com.flowstate.focus.ui.components.FrostedTopBar
import com.flowstate.focus.ui.components.FrostedTopBarMenu
import com.flowstate.focus.ui.components.LocalTopBarState
import com.flowstate.focus.ui.components.TopBarHeight
import com.flowstate.focus.ui.components.TopBarState
import com.flowstate.focus.ui.components.TopBarTopGap
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.dp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Groups
import com.flowstate.focus.ui.groups.GroupsScreen
import com.flowstate.focus.ui.groups.EmojiInbox
import com.flowstate.focus.ui.groups.GroupChatScreen
import com.flowstate.focus.ui.components.LocalGlassUi
import com.flowstate.focus.ui.components.LocalChatEmojiStyle
import com.flowstate.focus.ui.components.LocalGlassStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.flowstate.focus.domain.AppSettings
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.CompositionLocalProvider
import com.flowstate.focus.ui.components.BottomNavDock
import com.flowstate.focus.ui.components.LocalBottomBarExtra
import com.flowstate.focus.ui.components.TimerBarGap
import com.flowstate.focus.ui.components.TimerBarHeight
import com.flowstate.focus.ui.focus.TimerBar
import com.flowstate.focus.ui.focus.TimerBarViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import com.flowstate.focus.ui.components.NavTab
import com.flowstate.focus.ui.focus.FocusScreen
import com.flowstate.focus.ui.settings.BlockedAppsScreen
import com.flowstate.focus.ui.settings.SettingsScreen
import com.flowstate.focus.ui.stats.StatsScreen
import com.flowstate.focus.ui.tasks.TasksOpenRequest
import com.flowstate.focus.ui.tasks.TasksScreen

object Routes {
    const val FOCUS = "focus"
    const val GROUPS = "groups"
    const val TASKS = "tasks"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val BLOCKED = "blocked"
    const val GROUP_CHAT = "group_chat"
    const val EXAMS = "exams"
    const val WEEK_SESSIONS = "week_sessions"
    /** 1.8.0: one subject of one exam's syllabus, opened from the Syllabus tab of Tasks. */
    const val SYLLABUS_SUBJECT = "syllabus/{exam}/{subject}"
    fun syllabusSubject(examId: String, subject: String): String =
        "syllabus/" + android.net.Uri.encode(examId) + "/" + android.net.Uri.encode(subject)
}

private val Tabs = listOf(
    NavTab(Routes.FOCUS, "Focus", Icons.Rounded.Timer),
    NavTab(Routes.TASKS, "Tasks", Icons.Rounded.Checklist),
    NavTab(Routes.STATS, "Statistics", Icons.Rounded.BarChart),
    NavTab(Routes.GROUPS, "Groups", Icons.Rounded.Groups),
    NavTab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
)

@Composable
fun FlowstateAppUi(
    settings: AppSettings,
    openChatGroup: String? = null,
    openGroupId: String? = null,
    onChatGroupHandled: () -> Unit = {},
    onGroupHandled: () -> Unit = {},
    openRoute: String? = null,
    openAddTask: Boolean = false,
    onRouteHandled: () -> Unit = {},
) {
    val nav = rememberNavController()
    // 1.8.8: a tapped widget opens its screen. "+ Add task" also opens the Add task sheet, and the Syllabus rings
    // widget opens the Syllabus tab of Tasks.
    var tasksRequest by remember { mutableStateOf<TasksOpenRequest?>(null) }
    if (openRoute != null) {
        androidx.compose.runtime.LaunchedEffect(openRoute, openAddTask) {
            val target = when (openRoute) {
                com.flowstate.focus.MainActivity.ROUTE_TASKS, com.flowstate.focus.MainActivity.ROUTE_SYLLABUS -> Routes.TASKS
                com.flowstate.focus.MainActivity.ROUTE_EXAMS -> Routes.EXAMS
                com.flowstate.focus.MainActivity.ROUTE_STATS -> Routes.STATS
                com.flowstate.focus.MainActivity.ROUTE_GROUPS -> Routes.GROUPS
                else -> Routes.FOCUS
            }
            tasksRequest = when {
                openRoute == com.flowstate.focus.MainActivity.ROUTE_SYLLABUS -> TasksOpenRequest.SYLLABUS
                openRoute == com.flowstate.focus.MainActivity.ROUTE_TASKS && openAddTask -> TasksOpenRequest.ADD_TASK
                openRoute == com.flowstate.focus.MainActivity.ROUTE_TASKS -> TasksOpenRequest.TASKS
                else -> null
            }
            runCatching {
                if (nav.currentDestination?.route != target) {
                    nav.navigate(target) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                }
            }.onFailure { android.util.Log.w("Flowstate", "Could not open $target from a widget", it) }
            onRouteHandled()
        }
    }
    // Tapping a chat notification: wait for the group to load, select it and open its chat.
    if (openChatGroup != null) {
        val groupsVm: com.flowstate.focus.ui.groups.GroupsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
        androidx.compose.runtime.LaunchedEffect(openChatGroup) {
            val found = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                groupsVm.state.first { st -> st.groups.any { it.id == openChatGroup } }
            }
            if (found != null) {
                groupsVm.selectGroup(openChatGroup)
                // 1.8.7: when a chat is already open, switching the selected group is enough. Popping to Groups and
                // pushing a new chat destination threw away the open chat's screen state (and, before 1.8.7,
                // its unsent message).
                if (nav.currentDestination?.route != Routes.GROUP_CHAT) {
                    nav.navigate(Routes.GROUPS) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true }
                    nav.navigate(Routes.GROUP_CHAT) { launchSingleTop = true }
                }
            }
            onChatGroupHandled()
        }
    }
    if (openGroupId != null) {
        val groupsVm: com.flowstate.focus.ui.groups.GroupsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
        androidx.compose.runtime.LaunchedEffect(openGroupId) {
            val found = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                groupsVm.state.first { st -> st.groups.any { it.id == openGroupId } }
            }
            if (found != null) {
                groupsVm.selectGroup(openGroupId)
                nav.navigate(Routes.GROUPS) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            }
            onGroupHandled()
        }
    }
    val contentLayer = rememberGraphicsLayer()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    // 1.8.2: the bottom nav never hides; scrolling down collapses it into a circle instead.
    var navCollapsed by remember { mutableStateOf(false) }
    val topBar = remember { TopBarState() }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    // Collapse the nav after a short scroll down (content moving up), expand it again after a short scroll up.
    // Small moves in one direction add up, so a jittery finger does not flip it back and forth.
    val collapseThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollConnection = remember(collapseThresholdPx) {
        object : NestedScrollConnection {
            private var travel = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy == 0f) return Offset.Zero
                if ((dy < 0f) != (travel < 0f)) travel = 0f
                travel += dy
                if (travel < -collapseThresholdPx) navCollapsed = true
                else if (travel > collapseThresholdPx) navCollapsed = false
                return Offset.Zero
            }
        }
    }
    // The running (or paused) session, from the same timer engine the Focus screen and the timer service use.
    val timerVm: TimerBarViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val timerState by timerVm.state.collectAsState()

    val enter = fadeIn(tween(240, delayMillis = 80)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240, delayMillis = 80))
    val exit = fadeOut(tween(90))

    // MaterialTheme supplies color roles, but does not paint a background or set LocalContentColor.
    // A root Surface keeps plain text and controls readable in light, dark and dynamic themes.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        val navShown = Tabs.any { it.route == route } || route == Routes.EXAMS || route == Routes.WEEK_SESSIONS || route == Routes.SYLLABUS_SUBJECT
        // 1.8.2 timer bar: while a session runs or is paused, and not on Focus (or its
        // Exams screen), which already shows the timer.
        val showTimerBar = navShown && timerState.isActive &&
            route != Routes.FOCUS && route != Routes.EXAMS
        val bottomExtra = if (showTimerBar) TimerBarHeight + TimerBarGap else 0.dp
        CompositionLocalProvider(LocalBottomBarExtra provides bottomExtra, LocalBlurSource provides contentLayer, LocalTopBarState provides topBar, LocalGlassUi provides settings.glassUi, LocalGlassStyle provides settings.glassStyle, LocalChatEmojiStyle provides settings.chatEmoji) {
        Box(Modifier.fillMaxSize().nestedScroll(scrollConnection)) {
            NavHost(
                navController = nav,
                startDestination = Routes.FOCUS,
                modifier = Modifier.fillMaxSize().blurSource(contentLayer),
                enterTransition = { enter },
                exitTransition = { exit },
                popEnterTransition = { enter },
                popExitTransition = { exit },
            ) {
                composable(Routes.FOCUS) { FocusScreen(settings, onOpenExams = { nav.navigate(Routes.EXAMS) { launchSingleTop = true } }) }
                composable(Routes.EXAMS) { com.flowstate.focus.ui.exams.ExamsScreen() }
                composable(Routes.GROUPS) { GroupsScreen(settings, onOpenFocus = { nav.navigate(Routes.FOCUS) { launchSingleTop = true } }, onOpenChat = { nav.navigate(Routes.GROUP_CHAT) { launchSingleTop = true } }) }
                composable(Routes.GROUP_CHAT) { GroupChatScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.TASKS) {
                    TasksScreen(
                        settings,
                        onOpenSubject = { exam, subject -> nav.navigate(Routes.syllabusSubject(exam, subject)) { launchSingleTop = true } },
                        openRequest = tasksRequest,
                        onOpenRequestHandled = { tasksRequest = null },
                    )
                }
                composable(
                    Routes.SYLLABUS_SUBJECT,
                    arguments = listOf(
                        androidx.navigation.navArgument("exam") { type = androidx.navigation.NavType.StringType },
                        androidx.navigation.navArgument("subject") { type = androidx.navigation.NavType.StringType },
                    ),
                ) { entry ->
                    com.flowstate.focus.ui.syllabus.SyllabusSubjectScreen(
                        examId = entry.arguments?.getString("exam").orEmpty(),
                        subjectName = entry.arguments?.getString("subject").orEmpty(),
                        // "Focus on this": switch to the Focus tab the same way the nav bar does.
                        onOpenFocus = {
                            nav.navigate(Routes.FOCUS) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(Routes.STATS) { StatsScreen(settings) }
                composable(Routes.SETTINGS) { SettingsScreen(onOpenBlockedApps = { nav.navigate(Routes.BLOCKED) }, onOpenWeekSessions = { nav.navigate(Routes.WEEK_SESSIONS) { launchSingleTop = true } }) }
                composable(Routes.WEEK_SESSIONS) { com.flowstate.focus.ui.sessions.WeekSessionsScreen() }
                composable(Routes.BLOCKED) { BlockedAppsScreen(onBack = { nav.popBackStack() }) }
            }
            // Screen content scrolls under a soft blur at the top; the nav dock and bar stay crisp above it.
            // The group chat draws its own frosted bars, so the screen-edge blurs stay off there.
            if (route != Routes.GROUP_CHAT) {
                TopBlur(contentLayer, Modifier.align(Alignment.TopCenter))
                BottomBlur(contentLayer, Modifier.align(Alignment.BottomCenter))
            }
            // The Exams screen (1.7.0) keeps the frosted bar and the nav, with Focus highlighted; This week's
            // sessions (1.7.2) does the same with Settings highlighted.
            if (navShown) {
                val selectedRoute = when (route) {
                    Routes.EXAMS -> Routes.FOCUS
                    Routes.WEEK_SESSIONS -> Routes.SETTINGS
                    Routes.SYLLABUS_SUBJECT -> Routes.TASKS
                    else -> route
                }
                // Frosted top bar: back, the screen's title pill and, where it has options, the three-line menu.
                val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                FrostedTopBar(
                    state = topBar,
                    onBack = { if (!nav.popBackStack()) backDispatcher?.onBackPressed() },
                    modifier = Modifier.align(Alignment.TopCenter).padding(start = 16.dp, end = 16.dp, top = statusTop + TopBarTopGap),
                )
                FrostedTopBarMenu(
                    state = topBar,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = statusTop + TopBarTopGap + TopBarHeight + 10.dp),
                )
                // Every tab switch, by tap or by drag, brings the full nav back.
                androidx.compose.runtime.LaunchedEffect(selectedRoute) { navCollapsed = false }
                val onSelect: (NavTab) -> Unit = { tab ->
                    navCollapsed = false
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                BottomNavDock(
                        tabs = Tabs,
                        selectedRoute = selectedRoute,
                        collapsed = navCollapsed,
                        onSelect = onSelect,
                        onExpand = { navCollapsed = false },
                        modifier = Modifier.align(Alignment.BottomCenter),
                        timerBar = if (showTimerBar) {
                            {
                                TimerBar(
                                    state = timerState,
                                    onOpen = { onSelect(Tabs.first { it.route == Routes.FOCUS }) },
                                    onPause = timerVm::pause,
                                    onResume = timerVm::resume,
                                )
                            }
                        } else null,
                    )
            }
            // Emojis friends sent while the app was closed pop up over everything, once each.
            EmojiInbox()
        }
        }
    }
}
