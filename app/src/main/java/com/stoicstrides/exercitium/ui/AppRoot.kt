package com.stoicstrides.exercitium.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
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
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.screens.BodyScreen
import com.stoicstrides.exercitium.ui.screens.RoutinesScreen
import com.stoicstrides.exercitium.ui.screens.SettingsScreen
import com.stoicstrides.exercitium.ui.screens.TodayScreen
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

@Composable
fun AppRoot(vm: MainViewModel, settings: AppSettings) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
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

    BackHandler(enabled = tab != Tab.TODAY) { tab = Tab.TODAY }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize()) {
            val holder = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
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
                        Tab.TODAY -> TodayScreen(settings = settings, onBackup = onBackup)
                        Tab.ROUTINES -> RoutinesScreen()
                        Tab.BODY -> BodyScreen(settings = settings)
                        Tab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onChange = vm::updateSettings,
                            onBackup = onBackup,
                            onRestore = onRestore,
                        )
                    }
                }
            }
            BottomTabs(current = tab, onSelect = { tab = it })
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 88.dp, start = 12.dp, end = 12.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = Ex.shapes.card,
                containerColor = c.text,
                contentColor = c.background,
            )
        }
    }

    val pending by vm.pendingRestore.collectAsStateWithLifecycle()
    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            containerColor = c.surfaceRaised,
            title = { Text("Restore this backup?", style = Ex.type.title, color = c.text) },
            text = {
                Text(
                    "Made ${formatBackupDate(backup.createdAtMillis)}" +
                        (if (backup.appVersion.isNotBlank()) " with version ${backup.appVersion}" else "") +
                        ".\n\nEverything on this phone will be replaced with what's in the backup.",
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
private fun BottomTabs(current: Tab, onSelect: (Tab) -> Unit) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val candy = Ex.family == ThemeFamily.CANDY_PINK
    val pillWidth = 64.dp

    Column(Modifier.fillMaxWidth().background(c.surface)) {
        HorizontalDivider(color = c.outline, thickness = Ex.shapes.cardBorder)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(76.dp)
                .padding(horizontal = 8.dp),
        ) {
            val slot: Dp = maxWidth / Tab.entries.size
            val x by animateDpAsState(
                targetValue = slot * current.ordinal + (slot - pillWidth) / 2,
                animationSpec = if (reduced) snap<Dp>() else spring<Dp>(dampingRatio = 0.7f, stiffness = 480f),
                label = "tabPill",
            )
            Box(
                Modifier
                    .offset(x = x, y = 10.dp)
                    .size(width = pillWidth, height = 34.dp)
                    .clip(Ex.shapes.pill)
                    .background(if (candy) c.selection else c.accent.copy(alpha = 0.22f)),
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
        selected -> c.accent
        else -> c.textMuted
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
