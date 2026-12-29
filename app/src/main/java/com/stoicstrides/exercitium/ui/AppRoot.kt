package com.stoicstrides.exercitium.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.SnackbarData
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import com.stoicstrides.exercitium.ui.glass.rememberDrop
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.data.StorageTrouble
import com.stoicstrides.exercitium.data.backup.BackupManager
import com.stoicstrides.exercitium.data.db.KeepDamaged
import kotlinx.coroutines.delay
import com.stoicstrides.exercitium.ui.theme.screenBackground
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.CelebrationStyle
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.Celebration
import com.stoicstrides.exercitium.ui.components.CelebrationOverlay
import com.stoicstrides.exercitium.ui.screens.BodyScreen
import com.stoicstrides.exercitium.ui.screens.RoutinesScreen
import com.stoicstrides.exercitium.ui.screens.SettingsScreen
import com.stoicstrides.exercitium.ui.screens.TodayScreen
import com.stoicstrides.exercitium.ui.screens.RoutineEditorScreen
import com.stoicstrides.exercitium.ui.screens.StartWorkoutScreen
import com.stoicstrides.exercitium.ui.screens.ExerciseScreen
import com.stoicstrides.exercitium.ui.screens.BodyEntryScreen
import com.stoicstrides.exercitium.ui.screens.ColoursScreen
import com.stoicstrides.exercitium.ui.screens.WorkoutScreen
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import com.stoicstrides.exercitium.ui.screens.formatBackupDate
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.Motion

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.DateRange),
    ROUTINES("Routines", Icons.AutoMirrored.Filled.List),
    BODY("Body", Icons.Filled.Person),
    SETTINGS("Settings", Icons.Filled.Settings),
}

/** Full-screen pages that sit above the tabs. */
@Serializable
sealed interface Route {
    @Serializable data object Tabs : Route
    @Serializable data class WorkoutPage(val id: Long) : Route
    @Serializable data class RoutinePage(val id: Long) : Route
    @Serializable data object StartPage : Route
    @Serializable data class ExercisePage(val id: Long) : Route
    @Serializable data object ColoursPage : Route
    @Serializable data class BodyEntryPage(val id: Long, val importUri: String? = null) : Route
}

private val routeListSerializer = ListSerializer(Route.serializer())

/** Snackbars with an optional action, such as Undo. */
class Snacks(private val scope: CoroutineScope, val host: SnackbarHostState) {
    private var action: (() -> Unit)? = null

    /** Adds to the message that's up, if any, keeping its Undo. */
    fun add(text: String) {
        val up = host.currentSnackbarData?.visuals
        if (up?.actionLabel != null) show("${up.message}. $text", up.actionLabel, action) else show(text)
    }

    fun show(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        action = onAction
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(
                message = text,
                actionLabel = actionLabel,
                duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }
}

val LocalSnacks = staticCompositionLocalOf<Snacks> { error("Snacks not provided") }

/** Asks for the notification permission (needed for timer alerts) if it isn't granted yet. */
val LocalRequestNotifications = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun AppRoot(
    vm: MainViewModel,
    settings: AppSettings,
    openWorkoutRequest: Long? = null,
    onOpenWorkoutHandled: () -> Unit = {},
    lockedWorkoutId: Long? = null,
    onLeaveLocked: () -> Unit = {},
) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val gymVm: GymViewModel = viewModel(factory = GymViewModel.Factory)
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val stack = rememberSaveable(
        saver = Saver<SnapshotStateList<Route>, String>(
            save = { Json.encodeToString(routeListSerializer, it.toList()) },
            restore = { mutableStateListOf<Route>().apply { addAll(Json.decodeFromString(routeListSerializer, it)) } },
        ),
    ) { mutableStateListOf<Route>(Route.Tabs) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val snacks = remember(scope) { Snacks(scope, snackbar) }

    LaunchedEffect(vm) {
        vm.messages.collect { snacks.show(it) }
    }

    // Backups go through the system file picker, so no storage permission is needed.
    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.backupTo(uri) }
    val openBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.inspectBackup(uri) }
    val onBackup = { createBackup.launch(vm.suggestedBackupName()) }
    val onRestore = { openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }

    fun push(route: Route) {
        if (stack.lastOrNull() != route) stack.add(route)
    }
    val holder = rememberSaveableStateHolder()
    fun pop() {
        if (stack.size <= 1) return
        val gone = stack.removeAt(stack.lastIndex)
        // What was typed survives the phone turning, but not leaving the page.
        if (gone is Route.BodyEntryPage) holder.removeState(gone.toString())
    }
    val openWorkout: (Long) -> Unit = { id ->
        // Opening a workout from a routine page replaces the routine page.
        val top = stack.lastOrNull()
        if (top is Route.RoutinePage || top == Route.StartPage) stack.removeAt(stack.lastIndex)
        push(Route.WorkoutPage(id))
    }
    val openRoutine: (Long) -> Unit = { id -> push(Route.RoutinePage(id)) }
    val openExercise: (Long) -> Unit = { id -> push(Route.ExercisePage(id)) }

    LaunchedEffect(openWorkoutRequest) {
        val id = openWorkoutRequest ?: return@LaunchedEffect
        if (stack.lastOrNull() != Route.WorkoutPage(id)) openWorkout(id)
        onOpenWorkoutHandled()
    }

    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val requestNotifications: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BackHandler(enabled = lockedWorkoutId != null) { onLeaveLocked() }
    BackHandler(enabled = lockedWorkoutId == null && stack.size > 1) { pop() }
    BackHandler(enabled = stack.size == 1 && tab != Tab.TODAY) { tab = Tab.TODAY }

    val feel = Ex.feel
    val fx = remember { com.stoicstrides.exercitium.ui.fx.Fx() }
    CompositionLocalProvider(com.stoicstrides.exercitium.ui.fx.LocalFx provides fx, LocalSnacks provides snacks, LocalRequestNotifications provides requestNotifications) {
        Box(Modifier.fillMaxSize().screenBackground()) {
            // Over the lock screen, only the workout in progress is shown: nothing else in the app.
            if (lockedWorkoutId != null) {
                WorkoutScreen(workoutId = lockedWorkoutId, settings = settings, gymVm = gymVm, onClose = onLeaveLocked, onReplace = {})
            } else AnimatedContent(
                targetState = stack.size to stack.last(),
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                    } else if (feel.glass) {
                        pour(if (targetState.first >= initialState.first) 1 else -1, feel)
                    } else {
                        val forward = targetState.first >= initialState.first
                        val dir = if (forward) 1 else -1
                        (slideInHorizontally(Motion.glide()) { w -> dir * w / 3 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                            (slideOutHorizontally(Motion.glide()) { w -> -dir * w / 6 } + fadeOut(tween(Motion.QUICK)))
                    }
                },
                label = "pages",
            ) { (_, route) ->
                holder.SaveableStateProvider(route.toString()) {
                    when (route) {
                        Route.Tabs -> TabsPage(
                            tab = tab,
                            onTab = { tab = it },
                            settings = settings,
                            vm = vm,
                            gymVm = gymVm,
                            onBackup = onBackup,
                            onRestore = onRestore,
                            onOpenWorkout = openWorkout,
                            onOpenRoutine = openRoutine,
                            onStartWorkout = { push(Route.StartPage) },
                            onOpenExercise = openExercise,
                            onOpenBodyEntry = { id -> push(Route.BodyEntryPage(id)) },
                            onImportSheet = { uri -> push(Route.BodyEntryPage(0, uri)) },
                            onOpenColours = { push(Route.ColoursPage) },
                        )
                        is Route.WorkoutPage -> WorkoutScreen(
                            workoutId = route.id,
                            settings = settings,
                            gymVm = gymVm,
                            onClose = ::pop,
                            onReplace = { id ->
                                pop()
                                push(Route.WorkoutPage(id))
                            },
                        )
                        Route.StartPage -> StartWorkoutScreen(
                            settings = settings,
                            gymVm = gymVm,
                            onClose = ::pop,
                            onOpenWorkout = openWorkout,
                            onNewRoutine = {
                                stack.removeAt(stack.lastIndex)
                                gymVm.createRoutine(openRoutine)
                            },
                        )
                        Route.ColoursPage -> ColoursScreen(
                            settings = settings,
                            onChange = vm::updateSettings,
                            onClose = ::pop,
                        )
                        is Route.BodyEntryPage -> BodyEntryScreen(
                            entryId = route.id,
                            settings = settings,
                            onClose = ::pop,
                            importUri = route.importUri,
                        )
                        is Route.ExercisePage -> ExerciseScreen(
                            exerciseId = route.id,
                            settings = settings,
                            gymVm = gymVm,
                            onClose = ::pop,
                            onOpenWorkout = { id -> push(Route.WorkoutPage(id)) },
                        )
                        is Route.RoutinePage -> RoutineEditorScreen(
                            routineId = route.id,
                            settings = settings,
                            gymVm = gymVm,
                            onClose = ::pop,
                            onOpenWorkout = openWorkout,
                        )
                    }
                }
            }

            // On the tabs, snackbars sit above the tab bar. On full pages they sit at the top,
            // so they never cover the Tick button.
            val onTabs = stack.last() == Route.Tabs
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(if (onTabs) Alignment.BottomCenter else Alignment.TopCenter)
                    .then(if (onTabs) Modifier.navigationBarsPadding() else Modifier.statusBarsPadding())
                    .padding(
                        top = if (onTabs) 0.dp else 56.dp,
                        bottom = if (onTabs) 88.dp else 0.dp,
                        start = 12.dp,
                        end = 12.dp,
                    ),
            ) { data ->
                if (LocalGlass.current != null) {
                    GlassMessage(data)
                } else {
                    Snackbar(
                        snackbarData = data,
                        shape = Ex.shapes.card,
                        containerColor = c.text,
                        contentColor = c.background,
                        actionColor = c.accentSoft,
                    )
                }
            }

            // Over everything, messages included; whatever was there is still there afterwards.
            CelebrationHost(settings)
        }
    }

    // Keeps the date right past midnight and after coming back to the app.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                gymVm.refreshToday()
                delay(60_000)
            }
        }
    }

    TroubleDialogs(vm, onRestore)

    val pending by vm.pendingRestore.collectAsStateWithLifecycle()
    pending?.let { question ->
        val backup = question.backup
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            containerColor = c.surfaceRaised,
            title = { Text("Restore this backup?", style = Ex.type.title, color = c.text) },
            text = {
                Text(
                    "Made ${formatBackupDate(backup.createdAtMillis)}" +
                        (if (backup.appVersion.isNotBlank()) " with version ${backup.appVersion}" else "") +
                        ".\n\nIt holds ${backup.contents()}. This phone has ${question.hereWorkouts.of("workout")} and ${question.hereReadings.of("body reading")}." +
                        "\n\nEverything on this phone will be replaced. You can undo that afterwards, in Settings.",
                    style = Ex.type.body,
                    color = c.text,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::confirmRestore) {
                    Text("Restore", style = Ex.type.label, color = c.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::cancelRestore) { Text("Cancel", style = Ex.type.label) }
            },
        )
    }
}

@Composable
private fun TabsPage(
    tab: Tab,
    onTab: (Tab) -> Unit,
    settings: AppSettings,
    vm: MainViewModel,
    gymVm: GymViewModel,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenRoutine: (Long) -> Unit,
    onStartWorkout: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onOpenBodyEntry: (Long) -> Unit,
    onImportSheet: (String) -> Unit,
    onOpenColours: () -> Unit,
) {
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    // With glass on, the background stays still behind the pages, as something for them to move over.
    Column(Modifier.fillMaxSize().then(if (feel.glass) Modifier else Modifier.screenBackground())) {
        val holder = rememberSaveableStateHolder()
        AnimatedContent(
            targetState = tab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (reduced) {
                    fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                } else if (feel.glass) {
                    pour(if (targetState.ordinal > initialState.ordinal) 1 else -1, feel)
                } else {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(Motion.glide()) { w -> dir * w / 5 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                        (slideOutHorizontally(Motion.glide()) { w -> -dir * w / 5 } + fadeOut(tween(Motion.QUICK)))
                }
            },
            label = "tabs",
        ) { current ->
            holder.SaveableStateProvider(current.name) {
                when (current) {
                    Tab.TODAY -> TodayScreen(
                        settings = settings,
                        gymVm = gymVm,
                        onBackup = onBackup,
                        onOpenWorkout = onOpenWorkout,
                        onStartWorkout = onStartWorkout,
                    )
                    Tab.ROUTINES -> RoutinesScreen(gymVm = gymVm, onOpenRoutine = onOpenRoutine, onOpenExercise = onOpenExercise)
                    Tab.BODY -> BodyScreen(settings = settings, onOpenEntry = onOpenBodyEntry, onImport = onImportSheet)
                    Tab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onChange = vm::updateSettings,
                        onBackup = onBackup,
                        onRestore = onRestore,
                        onOpenColours = onOpenColours,
                        undoFrom = vm.undoFrom.collectAsStateWithLifecycle().value,
                        onUndoRestore = { vm.inspectKept(BackupManager.Kept.BEFORE_RESTORE) },
                    )
                }
            }
        }
        BottomTabs(current = tab, onSelect = onTab)
    }
}

/** Pages of glass: the new one swells into place as the old one sinks back. */
private fun pour(dir: Int, feel: com.stoicstrides.exercitium.ui.theme.Feel) =
    (slideInHorizontally(feel.slide()) { w -> dir * w / 4 } + scaleIn(feel.slide(), initialScale = 0.92f) + fadeIn(tween(Motion.MEDIUM))) togetherWith
        (slideOutHorizontally(feel.slide()) { w -> -dir * w / 8 } + scaleOut(tween(Motion.MEDIUM), targetScale = 0.95f) + fadeOut(tween(Motion.QUICK)))

/** The short message with its Undo, on a piece of glass. */
@Composable
private fun GlassMessage(data: SnackbarData) {
    val c = Ex.colors
    Row(
        Modifier.padding(12.dp).fillMaxWidth().plate(Ex.shapes.card, c.surfaceRaised, Pane.RAISED).heightIn(min = 52.dp).padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(data.visuals.message, style = Ex.type.body, color = c.text, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        data.visuals.actionLabel?.let { label ->
            TextButton(onClick = data::performAction) { Text(label, style = Ex.type.label, color = c.accent) }
        }
    }
}

@Composable
private fun BottomTabs(current: Tab, onSelect: (Tab) -> Unit) {
    val c = Ex.colors
    val candy = Ex.family == ThemeFamily.CANDY_PINK
    val pillWidth = 64.dp
    val glassy = LocalGlass.current != null

    // In glass, the bar is a piece of its own, floating clear of the edges.
    Column(if (glassy) Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp).plate(Ex.shapes.pill, c.surface, Pane.CARD) else Modifier.fillMaxWidth().background(c.surface)) {
        if (!glassy) HorizontalDivider(color = c.outline, thickness = Ex.shapes.cardBorder)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .then(if (glassy) Modifier else Modifier.navigationBarsPadding())
                .height(76.dp)
                .padding(horizontal = 8.dp),
        ) {
            val slot: Dp = maxWidth / Tab.entries.size
            val drop = rememberDrop(current.ordinal, 0.7f, 480f)
            val spread = drop.right.value - drop.left.value - 1f
            Box(
                Modifier
                    .offset(x = slot * drop.left.value + (slot - pillWidth) / 2, y = 10.dp + 5.dp * spread.coerceIn(0f, 1f))
                    .size(width = (pillWidth + slot * spread).coerceAtLeast(20.dp), height = 34.dp - 10.dp * spread.coerceIn(0f, 1f))
                    .plate(Ex.shapes.pill, if (candy) c.selection else if (glassy) c.accent else c.accent.copy(alpha = 0.22f), if (candy) Pane.TINT else if (glassy) Pane.ACCENT else Pane.RAISED),
            )
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEach { t ->
                    TabItem(
                        tab = t,
                        selected = t == current,
                        onClick = { onSelect(t) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = Ex.colors
    val view = LocalView.current
    val reduced = Ex.reducedMotion
    val candy = Ex.family == ThemeFamily.CANDY_PINK
    val interaction = remember { MutableInteractionSource() }
    val pressScale by com.stoicstrides.exercitium.ui.components.rememberPressScale(interaction, 0.9f)
    val pop by animateFloatAsState(
        targetValue = if (selected && !reduced) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 500f),
        label = "tabPop",
    )
    val iconTint = when {
        selected && candy -> c.onSelection
        selected -> if (LocalGlass.current != null) c.onAccent else c.accent
        else -> c.icon
    }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab) {
                if (!selected) Haptics.tick(view)
                onClick()
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(15.dp))
        Icon(
            tab.icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                },
        )
        Spacer(Modifier.height(9.dp))
        Text(
            tab.label,
            style = Ex.type.bodySmall,
            color = if (selected) c.text else c.textMuted,
        )
        Spacer(Modifier.width(0.dp))
    }
}

/** Shows personal-best and routine-complete celebrations, in the style chosen for the current theme. */
@Composable
private fun CelebrationHost(settings: AppSettings) {
    val context = LocalContext.current
    val snacks = LocalSnacks.current
    val reduced = Ex.reducedMotion
    val celebrations = remember { (context.applicationContext as com.stoicstrides.exercitium.ExercitiumApp).container.timers.celebrations }
    val now by androidx.compose.runtime.rememberUpdatedState(settings)
    var showing by remember { mutableStateOf<Celebration?>(null) }
    LaunchedEffect(celebrations) {
        celebrations.events.collect { cel ->
            when {
                cel is Celebration.Record && now.pbStyleNow() == CelebrationStyle.OFF -> {
                    snacks.add("Personal best: ${cel.summary(now)}")
                }
                // The workout's own "saved" message says it all.
                cel is Celebration.Finished && now.finishStyleNow() == CelebrationStyle.OFF -> Unit
                else -> {
                    // A moment for the set to land and flare first.
                    if (cel is Celebration.Record && now.pbStyleNow() == CelebrationStyle.STACK_DROP) kotlinx.coroutines.delay(420)
                    showing = cel
                }
            }
        }
    }
    val cel = showing ?: return
    val done = { showing = null }
    androidx.compose.runtime.key(cel) {
        when (cel) {
            is Celebration.Record -> if (settings.pbStyleNow() == CelebrationStyle.STACK_DROP && !reduced) {
                com.stoicstrides.exercitium.ui.fx.StackDrop(
                    drop = com.stoicstrides.exercitium.domain.PlateDrop.of(
                        cel.exercise.type, cel.set, cel.exercise.lowerIsBetter, settings.weightStepsKg, settings.gymWeightUnit, settings.distanceUnit,
                    ),
                    detail = cel.exercise.name,
                    onDone = done,
                )
            } else {
                CelebrationOverlay(
                    style = settings.pbStyleNow(),
                    title = "New personal best!",
                    detail = cel.exercise.name + " · " + cel.summary(settings),
                    onDone = done,
                )
            }
            is Celebration.Finished -> if (settings.finishStyleNow() == CelebrationStyle.TOTAL_LIFTED && !reduced) {
                com.stoicstrides.exercitium.ui.fx.TotalLifted(cel.total(settings), done)
            } else {
                CelebrationOverlay(
                    style = settings.finishStyleNow(),
                    title = "Routine complete!",
                    detail = listOfNotNull(
                        cel.routineName,
                        if (settings.finishStyleNow() == CelebrationStyle.TOTAL_LIFTED && cel.volumeKg > 0) Units.formatGymWeight(cel.volumeKg, settings.gymWeightUnit) + " lifted" else null,
                        cel.sets.of("set"),
                        "${cel.minutes} min",
                    ).joinToString(" · "),
                    onDone = done,
                )
            }
        }
    }
}

private fun Int.of(what: String) = "$this $what" + if (this == 1) "" else "s"

/** "52 workouts (the latest on 22 Dec 2026), 14 exercises, 3 routines and 8 body readings". */
private fun com.stoicstrides.exercitium.data.backup.BackupFile.contents(): String {
    val latest = data.workouts.maxOfOrNull { it.startedAt }?.takeIf { it > 0 }?.let { " (the latest ${formatBackupDate(it).substringBefore(" at ")})" }.orEmpty()
    return "${data.workouts.size.of("workout")}$latest, ${data.exercises.size.of("exercise")}, ${data.routines.count { !it.archived }.of("routine")} and ${data.bodyEntries.size.of("body reading")}"
}

/** Says so when the phone couldn't save, or when the saved workouts couldn't be read. */
@Composable
private fun TroubleDialogs(vm: MainViewModel, onRestore: () -> Unit) {
    val c = Ex.colors
    val context = LocalContext.current
    val damaged by KeepDamaged.found.collectAsStateWithLifecycle()
    val trouble by StorageTrouble.message.collectAsStateWithLifecycle()
    if (damaged) {
        val copy = remember { vm.lastBackupCopy }
        AlertDialog(
            onDismissRequest = {},
            containerColor = c.surfaceRaised,
            title = { Text("Your saved workouts couldn't be read", style = Ex.type.title, color = c.text) },
            text = {
                Text(
                    "The file they were in is damaged, so Exercitium has started an empty one. The damaged file is still on this phone.\n\n" +
                        (if (copy != null) "There's a copy of your last backup, made ${formatBackupDate(copy)}." else "If you have a backup, restore it now."),
                    style = Ex.type.body,
                    color = c.text,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    KeepDamaged.told(context)
                    if (copy != null) vm.inspectKept(BackupManager.Kept.LAST_BACKUP) else onRestore()
                }) { Text(if (copy != null) "Use that copy" else "Restore a backup", style = Ex.type.label) }
            },
            dismissButton = { TextButton(onClick = { KeepDamaged.told(context) }) { Text("Not now", style = Ex.type.label) } },
        )
    }
    trouble?.let { message ->
        AlertDialog(
            onDismissRequest = StorageTrouble::clear,
            containerColor = c.surfaceRaised,
            title = { Text("Couldn't save", style = Ex.type.title, color = c.text) },
            text = { Text("$message\n\nFree some space, then try again.", style = Ex.type.body, color = c.text) },
            confirmButton = {
                TextButton(onClick = {
                    StorageTrouble.clear()
                    // Everything is read afresh.
                    (context as? androidx.activity.ComponentActivity)?.let {
                        it.viewModelStore.clear()
                        it.recreate()
                    }
                }) { Text("Try again", style = Ex.type.label) }
            },
            dismissButton = { TextButton(onClick = StorageTrouble::clear) { Text("Close", style = Ex.type.label) } },
        )
    }
}

private fun Celebration.Record.summary(s: AppSettings): String = com.stoicstrides.exercitium.domain.WorkoutLogic.summary(
    exercise.type,
    if (exercise.type == ExerciseType.WEIGHT_REPS || exercise.type == ExerciseType.REPS) set.copy(durationSec = null) else set,
    s.gymWeightUnit,
    s.distanceUnit,
)

/** The weight moved, or the number of sets for a workout without weights. */
private fun Celebration.Finished.total(s: AppSettings): com.stoicstrides.exercitium.ui.fx.WorkoutTotal {
    val amount = Units.gymValue(volumeKg, s.gymWeightUnit).roundToInt()
    val across = "${sets.of("set")} across ${exercises.of("exercise")}"
    val title = "${routineName ?: "Workout"} done"
    return if (amount > 0) {
        com.stoicstrides.exercitium.ui.fx.WorkoutTotal(title, "You lifted", amount, if (s.gymWeightUnit == GymWeightUnit.KILOGRAMS) "kilograms" else "pounds", "$across · $minutes min")
    } else {
        com.stoicstrides.exercitium.ui.fx.WorkoutTotal(title, "You did", sets, if (sets == 1) "set" else "sets", "${exercises.of("exercise")} · $minutes min")
    }
}
