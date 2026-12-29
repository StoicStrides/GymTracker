package com.stoicstrides.exercitium.ui.screens

import androidx.compose.runtime.mutableIntStateOf
import com.stoicstrides.exercitium.ui.safeScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.stoicstrides.exercitium.ui.components.ChartSeries
import com.stoicstrides.exercitium.ui.components.MultiLineChart
import androidx.compose.ui.platform.LocalContext
import com.stoicstrides.exercitium.data.sheet.SheetReader
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stoicstrides.exercitium.ExercitiumApp
import com.stoicstrides.exercitium.data.BodyRepository
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.Goal
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.BodyStats
import com.stoicstrides.exercitium.domain.EntryWithValues
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ConfirmDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.LineChart
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberEntryDialog
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.components.StonePoundsEntryDialog
import com.stoicstrides.exercitium.ui.theme.Ex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BodyViewModel(val body: BodyRepository, private val gym: GymRepository) : ViewModel(safeScope()) {
    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val measures = body.dao.observeMeasures().stateIn(viewModelScope, sharing, emptyList())
    val entries = combine(body.dao.observeEntries(), body.dao.observeValues()) { e, v -> BodyStats.join(e, v) }
        .stateIn(viewModelScope, sharing, null)
    val goals = gym.dao.observeGoals(Goal.SCOPE_BODY, null).stateIn(viewModelScope, sharing, emptyList())

    init {
        viewModelScope.launch { body.ensureBuiltIns() }
    }

    fun setGoal(m: BodyMeasure, value: Double?) = viewModelScope.launch { gym.setGoal(Goal.SCOPE_BODY, null, m.code, value) }
    fun setShown(m: BodyMeasure, shown: Boolean) = viewModelScope.launch { body.updateMeasure(m.copy(showOnGraph = shown)) }
    fun saveMeasure(m: BodyMeasure?, name: String, kind: MeasureKind, unitLabel: String?) = viewModelScope.launch {
        if (m == null) body.addMeasure(name, kind, unitLabel)
        else body.updateMeasure(m.copy(name = name, kind = kind, unitLabel = unitLabel?.ifBlank { null }))
    }
    fun removeMeasure(m: BodyMeasure) = viewModelScope.launch { body.removeMeasure(m.id) }
    fun restoreMeasure(m: BodyMeasure) = viewModelScope.launch { body.updateMeasure(m.copy(archived = false)) }
    suspend fun hasValues(m: BodyMeasure) = body.hasValues(m.id)
    fun saveEntry(entryId: Long?, takenAt: Long, values: Map<Long, Double>, onDone: () -> Unit) = viewModelScope.launch {
        body.saveEntry(entryId, takenAt, values)
        onDone()
    }
    fun deleteEntry(entryId: Long, onDone: () -> Unit) = viewModelScope.launch {
        body.deleteEntry(entryId)
        onDone()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ExercitiumApp).container
                BodyViewModel(c.body, c.gym)
            }
        }
    }
}

private enum class BodyRange(val label: String, val days: Long?) { M1("1M", 31), M3("3M", 92), Y1("1Y", 366), ALL("All", null) }

private val entryDate = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)

/** Latest readings, small stacked graphs (one per reading, so each keeps its own scale) and history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BodyScreen(settings: AppSettings, onOpenEntry: (Long) -> Unit, onImport: (String) -> Unit) {
    val context = LocalContext.current
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var importChoice by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImport(uri.toString())
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val target = cameraUri
        if (ok && target != null) onImport(target)
    }
    val vm: BodyViewModel = viewModel(factory = BodyViewModel.Factory)
    val measures by vm.measures.collectAsStateWithLifecycle()
    val loaded by vm.entries.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val entries = loaded.orEmpty()
    val unit = settings.bodyWeightUnit
    val c = Ex.colors
    val active = measures.filter { !it.archived }
    var rangeName by rememberSaveable { mutableStateOf(BodyRange.ALL.name) }
    val range = BodyRange.valueOf(rangeName)
    var goalFor by remember { mutableStateOf<BodyMeasure?>(null) }
    var managing by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now().toEpochDay() }

    var together by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<EntryWithValues?>(null) }

    ScreenColumn {
        ScreenHeader("Body")

        if (loaded != null && entries.isEmpty()) {
            MutedText("Add your first reading: weight, muscle, fat, hydration, or whatever your gym machine gives you.")
        }

        if (entries.isNotEmpty()) {
            ExCard(title = "Latest") {
                active.forEach { m ->
                    BodyStats.latest(entries, m.id)?.let { latest ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = Ex.type.body, color = c.text)
                                MutedText(
                                    listOfNotNull(
                                        LocalDate.ofEpochDay(latest.entry.epochDay).format(DateTimeFormatter.ofPattern("d MMM", Locale.UK)),
                                        BodyStats.change(m, latest, unit),
                                    ).joinToString(" \u00b7 "),
                                )
                            }
                            Text(BodyStats.format(m, latest.value, unit), style = Ex.type.title, color = c.accent)
                        }
                    }
                }
            }

            ExCard(title = "Graphs") {
                com.stoicstrides.exercitium.ui.components.SegmentedChoice(
                    options = listOf(false, true),
                    current = together,
                    label = { if (it) "All together" else "Separate" },
                    onSelect = { together = it },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    active.forEach { m ->
                        ExButton(
                            m.name,
                            onClick = { vm.setShown(m, !m.showOnGraph) },
                            kind = if (m.showOnGraph) ButtonKind.Primary else ButtonKind.Secondary,
                            haptic = com.stoicstrides.exercitium.ui.theme.Haptics::tick,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BodyRange.entries.forEach { r ->
                        ExButton(
                            r.label,
                            onClick = { rangeName = r.name },
                            kind = if (r == range) ButtonKind.Primary else ButtonKind.Secondary,
                            haptic = com.stoicstrides.exercitium.ui.theme.Haptics::tick,
                        )
                    }
                }
                fun inRange(points: List<com.stoicstrides.exercitium.domain.ChartPoint>) =
                    points.filter { range.days == null || it.epochDay >= today - range.days }
                if (together) {
                    val series = active.filter { it.showOnGraph && it.code in TOGETHER_COLOURS }.map { m ->
                        ChartSeries(
                            label = m.name,
                            color = TOGETHER_COLOURS.getValue(m.code),
                            points = inRange(BodyStats.series(entries, m.id)),
                            rightAxis = m.kind != MeasureKind.BODY_WEIGHT,
                            format = { BodyStats.format(m, it, unit) },
                        )
                    }
                    MultiLineChart(
                        series = series,
                        leftPad = if (unit == BodyWeightUnit.STONE_POUNDS) 92.dp else 64.dp,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        series.filter { it.points.isNotEmpty() }.forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(s.color),
                                )
                                Text(
                                    " ${s.label}" + if (s.rightAxis) " (right)" else " (left)",
                                    style = Ex.type.bodySmall,
                                    color = c.text,
                                )
                            }
                        }
                    }
                } else {
                    active.filter { it.showOnGraph }.forEach { m ->
                        val points = remember(entries, m.id, range) { inRange(BodyStats.series(entries, m.id)) }
                        if (points.isNotEmpty()) {
                            val goal = goals.firstOrNull { it.metric == m.code }?.value
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, style = Ex.type.label, color = c.text)
                                    if (goal != null) MutedText("Goal ${BodyStats.format(m, goal, unit)}")
                                }
                                GoalMenu(hasGoal = goal != null, onSet = { goalFor = m }, onRemove = { vm.setGoal(m, null) })
                            }
                            LineChart(
                                points = points,
                                goal = goal,
                                format = { BodyStats.format(m, it, unit) },
                                height = 140.dp,
                                leftPad = if (m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS) 92.dp else 64.dp,
                            )
                        }
                    }
                }
            }
        }

        ExButton(
            "Add reading",
            onClick = { onOpenEntry(0L) },
            icon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        )
        ExButton(
            "Import result sheet",
            onClick = { importChoice = true },
            kind = ButtonKind.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )

        if (entries.isNotEmpty()) {
            ExCard(title = "History") {
                var show by rememberSaveable { mutableIntStateOf(20) }
                entries.take(show).forEach { e ->
                    EntryRow(e, active, unit, onEdit = { onOpenEntry(e.entry.id) }, onDelete = { deleting = e })
                }
                if (entries.size > show) ExButton("Show more", onClick = { show += 30 }, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
            }
        }

        ExButton("Manage readings", onClick = { managing = true }, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
    }

    deleting?.let { e ->
        ConfirmDialog(
            title = "Delete this reading?",
            text = "All the readings from ${LocalDate.ofEpochDay(e.entry.epochDay).format(entryDate)} will be removed.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteEntry(e.entry.id) {}
            },
            onDismiss = { deleting = null },
        )
    }

    goalFor?.let { m ->
        val current = goals.firstOrNull { it.metric == m.code }?.value
        BodyGoalDialog(m, current, unit, onDismiss = { goalFor = null }) { v ->
            vm.setGoal(m, v)
            goalFor = null
        }
    }
    if (managing) ManageReadingsDialog(measures, vm, onDismiss = { managing = false })
    if (importChoice) {
        AlertDialog(
            onDismissRequest = { importChoice = false },
            containerColor = c.surfaceRaised,
            title = { Text("Import result sheet", style = Ex.type.title, color = c.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MutedText("Read on this phone. You'll check every value before it's saved.")
                    ExButton("Choose a photo or screenshot", onClick = {
                        importChoice = false
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.fillMaxWidth())
                    ExButton("Take a photo", onClick = {
                        importChoice = false
                        val target = SheetReader.cameraTarget(context)
                        cameraUri = target.toString()
                        takePhoto.launch(target)
                    }, kind = ButtonKind.Secondary, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { importChoice = false }) { Text("Cancel", style = Ex.type.label) } },
        )
    }
}

@Composable
private fun EntryRow(e: EntryWithValues, measures: List<BodyMeasure>, unit: BodyWeightUnit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val c = Ex.colors
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(LocalDate.ofEpochDay(e.entry.epochDay).format(entryDate), style = Ex.type.body, color = c.text)
            MutedText(
                measures.mapNotNull { m -> e.values[m.id]?.let { "${m.name} ${BodyStats.format(m, it, unit)}" } }
                    .joinToString(" \u00b7 ").ifBlank { "No readings" },
            )
        }
        androidx.compose.foundation.layout.Box {
            com.stoicstrides.exercitium.ui.components.IconButton(onClick = { open = true }) {
                androidx.compose.material3.Icon(Icons.Filled.MoreVert, contentDescription = "Reading options", tint = c.icon)
            }
            com.stoicstrides.exercitium.ui.glass.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                com.stoicstrides.exercitium.ui.components.DropdownMenuItem(text = { Text("Edit") }, onClick = { open = false; onEdit() })
                com.stoicstrides.exercitium.ui.components.DropdownMenuItem(text = { Text("Delete", color = c.danger) }, onClick = { open = false; onDelete() })
            }
        }
    }
}

@Composable
private fun GoalMenu(hasGoal: Boolean, onSet: () -> Unit, onRemove: () -> Unit) {
    val c = Ex.colors
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        com.stoicstrides.exercitium.ui.components.IconButton(onClick = { open = true }) {
            androidx.compose.material3.Icon(Icons.Filled.MoreVert, contentDescription = "Goal options", tint = c.icon)
        }
        com.stoicstrides.exercitium.ui.glass.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            com.stoicstrides.exercitium.ui.components.DropdownMenuItem(text = { Text(if (hasGoal) "Change goal" else "Set goal") }, onClick = { open = false; onSet() })
            if (hasGoal) {
                com.stoicstrides.exercitium.ui.components.DropdownMenuItem(text = { Text("Remove goal", color = c.danger) }, onClick = { open = false; onRemove() })
            }
        }
    }
}

/** Fixed colours for the all-together graph. */
private val TOGETHER_COLOURS = mapOf(
    "weight" to Color(0xFF8E5CFF),
    "fat" to Color(0xFFF2C230),
    "muscle" to Color(0xFFE5484D),
    "hydration" to Color(0xFF3D8BFD),
)

/** Goal entry in the person's units. */
@Composable
private fun BodyGoalDialog(
    m: BodyMeasure,
    current: Double?,
    unit: BodyWeightUnit,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
) {
    if (m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS) {
        StonePoundsEntryDialog(title = "Goal weight", initialKg = current ?: 70.0, onDismiss = onDismiss, onConfirm = onSave)
    } else {
        val inLb = m.kind == MeasureKind.MASS && BodyStats.massInLb(unit)
        NumberEntryDialog(
            title = "Goal ${m.name.lowercase()}",
            initial = current?.let { Units.formatNumber(if (inLb) Units.kgToLb(it) else it, 1) } ?: "",
            suffix = when (m.kind) {
                MeasureKind.BODY_WEIGHT -> "kg"
                MeasureKind.MASS -> if (inLb) "lb" else "kg"
                MeasureKind.PERCENT -> "%"
                MeasureKind.NUMBER -> m.unitLabel ?: ""
            },
            onDismiss = onDismiss,
            onConfirm = { v -> if (m.kind != MeasureKind.PERCENT || v <= 100) onSave(if (inLb) Units.lbToKg(v) else v) },
        )
    }
}

/** Add, rename, hide or bring back readings. */
@Composable
private fun ManageReadingsDialog(measures: List<BodyMeasure>, vm: BodyViewModel, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<BodyMeasure?>(null) }
    var adding by remember { mutableStateOf(false) }
    val c = Ex.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        title = { Text("Readings", style = Ex.type.title, color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                measures.filter { !it.archived }.forEach { m ->
                    ListRow(title = m.name, subtitle = kindLabel(m), onClick = { editing = m })
                }
                val hidden = measures.filter { it.archived }
                if (hidden.isNotEmpty()) {
                    MutedText("Hidden")
                    hidden.forEach { m -> ListRow(title = m.name, subtitle = "Tap to show again", onClick = { vm.restoreMeasure(m) }) }
                }
                ExButton("Add a reading type", onClick = { adding = true }, kind = ButtonKind.Quiet, icon = Icons.Filled.Add)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", style = Ex.type.label) } },
    )
    if (adding) MeasureDialog(null, false, vm, onDismiss = { adding = false })
    editing?.let { m ->
        val used by produceState<Boolean?>(null, m.id) { value = vm.hasValues(m) }
        used?.let { MeasureDialog(m, it, vm, onDismiss = { editing = null }) }
    }
}

private fun kindLabel(m: BodyMeasure) = when (m.kind) {
    MeasureKind.BODY_WEIGHT -> "Body weight"
    MeasureKind.MASS -> "Mass (kg or lb)"
    MeasureKind.PERCENT -> "Percentage"
    MeasureKind.NUMBER -> "Number" + (m.unitLabel?.let { " ($it)" } ?: "")
}

@Composable
private fun MeasureDialog(m: BodyMeasure?, used: Boolean, vm: BodyViewModel, onDismiss: () -> Unit) {
    val c = Ex.colors
    var name by remember { mutableStateOf(m?.name ?: "") }
    var kind by remember { mutableStateOf(m?.kind ?: MeasureKind.NUMBER) }
    var unitLabel by remember { mutableStateOf(m?.unitLabel ?: "") }
    var confirmRemove by remember { mutableStateOf(false) }
    val lockKind = used || m?.kind == MeasureKind.BODY_WEIGHT
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        title = { Text(if (m == null) "New reading type" else "Edit reading", style = Ex.type.title, color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(200) },
                    label = { Text("Name, such as Bone mass") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!lockKind) {
                    listOf(MeasureKind.PERCENT, MeasureKind.MASS, MeasureKind.NUMBER).forEach { k ->
                        ExButton(
                            when (k) {
                                MeasureKind.PERCENT -> "Percentage"
                                MeasureKind.MASS -> "Mass (kg or lb)"
                                else -> "Number"
                            },
                            onClick = { kind = k },
                            kind = if (kind == k) ButtonKind.Primary else ButtonKind.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    MutedText(kindLabel(m ?: BodyMeasure(kind = kind)) + (if (used) " · fixed once it has readings" else ""))
                }
                if (kind == MeasureKind.NUMBER) {
                    OutlinedTextField(
                        value = unitLabel,
                        onValueChange = { unitLabel = it },
                        label = { Text("Unit (optional), such as kcal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (m != null && m.kind != MeasureKind.BODY_WEIGHT) {
                    ExButton("Hide this reading", onClick = { confirmRemove = true }, kind = ButtonKind.Quiet)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.saveMeasure(m, name, kind, if (kind == MeasureKind.NUMBER) unitLabel else null)
                onDismiss()
            }) { Text("Save", style = Ex.type.label) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) } },
    )
    if (confirmRemove && m != null) {
        ConfirmDialog(
            title = "Hide ${m.name}?",
            text = "It disappears from new readings and graphs. Past readings are kept, and you can show it again from Manage readings.",
            confirmLabel = "Hide",
            danger = true,
            onConfirm = {
                confirmRemove = false
                vm.removeMeasure(m)
                onDismiss()
            },
            onDismiss = { confirmRemove = false },
        )
    }
}
