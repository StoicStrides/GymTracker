package com.stoicstrides.exercitium.ui.screens

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.components.Dial
import com.stoicstrides.exercitium.ui.components.RollingNumber
import kotlin.math.roundToInt
import com.stoicstrides.exercitium.ui.theme.screenBackground
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.stoicstrides.exercitium.data.sheet.SheetReader
import com.stoicstrides.exercitium.ui.components.ExCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.stoicstrides.exercitium.ui.components.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.BodyStats
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ConfirmDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_MS = 86_400_000L

/** Add or edit one dated set of readings. Leave a box empty to skip that reading. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyEntryScreen(entryId: Long, settings: AppSettings, onClose: () -> Unit, importUri: String? = null) {
    val context = LocalContext.current
    val vm: BodyViewModel = viewModel(factory = BodyViewModel.Factory)
    val measures by vm.measures.collectAsStateWithLifecycle()
    val loaded by vm.entries.collectAsStateWithLifecycle()
    val c = Ex.colors
    val unit = settings.bodyWeightUnit
    val isNew = entryId <= 0
    val existing = if (isNew) null else loaded?.firstOrNull { it.entry.id == entryId }
    val zone = ZoneId.systemDefault()

    // Saved, so turning the phone or switching to dark mode never empties a half-filled page.
    var takenAt by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    val texts = rememberSaveable(saver = byMeasure<String>()) { mutableStateMapOf() }
    // The full value behind each box that was filled in rather than typed, which shows only one decimal.
    val exact = rememberSaveable(saver = byMeasure<Double>()) { mutableStateMapOf() }
    var stText by rememberSaveable { mutableStateOf("") }
    var lbText by rememberSaveable { mutableStateOf("") }
    var ready by rememberSaveable { mutableStateOf(isNew && importUri == null) }
    var importing by rememberSaveable { mutableStateOf(importUri != null) }
    var saving by remember { mutableStateOf(false) }
    var importImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var notFound by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var importProblem by remember { mutableStateOf<String?>(null) }

    /** What a value looks like in its box or, for stone and pounds, its two boxes. */
    fun shownAs(m: BodyMeasure, v: Double): List<String> = when {
        m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS ->
            Units.kgToStonePounds(v).let { listOf(it.stone.toString(), Units.formatNumber(it.pounds, 1)) }
        m.kind == MeasureKind.MASS && BodyStats.massInLb(unit) -> listOf(Units.formatNumber(Units.kgToLb(v), 1))
        else -> listOf(Units.formatNumber(v, 1))
    }

    fun fill(values: Map<Long, Double>) {
        measures.forEach { m ->
            val v = values[m.id] ?: return@forEach
            exact[m.id] = v
            val shown = shownAs(m, v)
            if (shown.size == 2) {
                stText = shown[0]
                lbText = shown[1]
            } else {
                texts[m.id] = shown[0]
            }
        }
    }

    // Read the result sheet once. Nothing is saved until Save is tapped.
    LaunchedEffect(importUri, measures.isNotEmpty()) {
        if (importUri != null && importing && measures.isNotEmpty()) {
            try {
                val bitmap = SheetReader.load(context, Uri.parse(importUri))
                importImage = bitmap.asImageBitmap()
                val active = measures.filter { !it.archived }
                val parsed = SheetReader.read(bitmap, active)
                parsed.takenAt?.atZone(zone)?.toInstant()?.toEpochMilli()
                    ?.takeIf { it <= System.currentTimeMillis() }
                    ?.let { takenAt = it }
                fill(parsed.values)
                notFound = active.map { it.id }.toSet() - parsed.values.keys
                if (parsed.values.isEmpty()) importProblem = "No readings found. Type them in, or try a sharper, straighter photo."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                importProblem = "Couldn't read that image. You can still type the readings in."
            }
            importing = false
            ready = true
        }
    }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Fill the boxes once from the saved entry.
    LaunchedEffect(existing != null, measures.isNotEmpty()) {
        if (!ready && existing != null && measures.isNotEmpty()) {
            takenAt = existing.entry.takenAt
            fill(existing.values)
            ready = true
        }
    }

    val shown = measures.filter { !it.archived || existing?.values?.containsKey(it.id) == true }

    // Parse everything; any invalid box blocks saving.
    var anyInvalid = false
    val values = mutableMapOf<Long, Double>()
    shown.forEach { m ->
        if (m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS) {
            if (stText.isNotBlank() || lbText.isNotBlank()) {
                val st = stText.trim().ifBlank { "0" }.toIntOrNull()
                val lb = if (lbText.isBlank()) 0.0 else Units.parseDecimal(lbText)
                if (st == null || st < 0 || lb == null || lb >= 14) anyInvalid = true
                else values[m.id] = Units.stonePoundsToKg(st, lb)
            }
        } else {
            val t = texts[m.id].orEmpty()
            if (t.isNotBlank()) {
                val v = BodyStats.parse(m, t, unit)
                if (v == null) anyInvalid = true else values[m.id] = v
            }
        }
    }
    // A box nobody has changed keeps its full value, not the rounded one it shows.
    shown.forEach { m ->
        val v = exact[m.id] ?: return@forEach
        val now = if (m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS) listOf(stText, lbText) else listOf(texts[m.id].orEmpty())
        if (m.id in values && now == shownAs(m, v)) values[m.id] = v
    }
    val canSave = ready && !anyInvalid && values.isNotEmpty() && !saving
    // One tap, one reading. It frees itself again in case the save didn't work.
    LaunchedEffect(saving) {
        if (saving) {
            delay(2_000)
            saving = false
        }
    }
    // The photo itself isn't kept when the page is rebuilt, so load it again beside the values.
    LaunchedEffect(importUri, importing) {
        if (importUri != null && !importing && importImage == null) {
            importImage = runCatching { SheetReader.load(context, Uri.parse(importUri)).asImageBitmap() }.getOrNull()
        }
    }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = when {
                importUri != null -> "Check imported reading"
                isNew -> "New reading"
                else -> "Edit reading"
            },
            onBack = onClose,
            actions = {
                if (!isNew) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete reading", tint = c.icon)
                    }
                }
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Instant.ofEpochMilli(takenAt).atZone(zone).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)),
                    style = Ex.type.body,
                    color = c.text,
                    modifier = Modifier.weight(1f),
                )
                ExButton("Change date", onClick = { picking = true }, kind = ButtonKind.Quiet)
            }
            if (importUri != null) {
                ImportPanel(importing, importImage, importProblem)
            }
            if (ready) {
                val lastWeight = loaded?.sortedByDescending { it.entry.takenAt }?.firstOrNull { it.entry.id != entryId && it.entry.takenAt <= takenAt }
                shown.forEach { m ->
                    if (m.kind == MeasureKind.BODY_WEIGHT) {
                        BodyWeightDial(
                            valueKg = values[m.id],
                            lastKg = lastWeight?.values?.get(m.id) ?: loaded?.firstNotNullOfOrNull { it.values[m.id] },
                            unit = unit,
                            onPick = { kg -> fill(mapOf(m.id to kg)) },
                        )
                    }
                    MeasureField(m, unit, texts, stText, lbText, { stText = it }, { lbText = it }, missing = m.id in notFound)
                }
                MutedText("Leave a box empty to skip that reading.")
            }
        }
        ExButton(
            "Save",
            onClick = {
                if (!saving) {
                    saving = true
                    vm.saveEntry(existing?.entry?.id, takenAt, values, onClose)
                }
            },
            enabled = canSave,
            icon = Icons.Filled.Check,
            haptic = Haptics::confirm,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }

    if (picking) {
        val current = Instant.ofEpochMilli(takenAt).atZone(zone)
        val today = LocalDate.now().toEpochDay()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current.toLocalDate().toEpochDay() * DAY_MS,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS <= today
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val day = LocalDate.ofEpochDay(ms / DAY_MS)
                        takenAt = day.atTime(current.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state)
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "Delete this reading?",
            text = "All the readings from this date will be removed.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = {
                confirmDelete = false
                vm.deleteEntry(existing.entry.id, onClose)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Keeps a map of boxes, by measure id, when the page is rebuilt. */
private fun <T : Any> byMeasure() = listSaver<SnapshotStateMap<Long, T>, Any>(
    save = { map -> map.entries.flatMap { listOf(it.key, it.value) } },
    restore = { flat ->
        mutableStateMapOf<Long, T>().apply {
            @Suppress("UNCHECKED_CAST")
            flat.chunked(2).forEach { (k, v) -> put(k as Long, v as T) }
        }
    },
)

@Composable
private fun MeasureField(
    m: BodyMeasure,
    unit: BodyWeightUnit,
    texts: MutableMap<Long, String>,
    stText: String,
    lbText: String,
    onSt: (String) -> Unit,
    onLb: (String) -> Unit,
    missing: Boolean = false,
) {
    val c = Ex.colors
    val numeric = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    if (m.kind == MeasureKind.BODY_WEIGHT && unit == BodyWeightUnit.STONE_POUNDS) {
        val bad = (stText.isNotBlank() || lbText.isNotBlank()) &&
            (stText.trim().ifBlank { "0" }.toIntOrNull() == null || (lbText.isNotBlank() && (Units.parseDecimal(lbText)?.let { it >= 14 } ?: true)))
        Text(m.name + if (missing && stText.isBlank() && lbText.isBlank()) " \u00b7 not found on the sheet" else "", style = Ex.type.label, color = c.text)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = stText, onValueChange = onSt, singleLine = true, isError = bad,
                suffix = { Text("st") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = Ex.type.body.copy(color = c.text), modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lbText, onValueChange = onLb, singleLine = true, isError = bad,
                suffix = { Text("lb") }, keyboardOptions = numeric,
                textStyle = Ex.type.body.copy(color = c.text), modifier = Modifier.weight(1f),
            )
        }
    } else {
        val t = texts[m.id].orEmpty()
        val bad = t.isNotBlank() && BodyStats.parse(m, t, unit) == null
        val support: (@Composable () -> Unit)? = when {
            bad -> {
                { Text(if (m.kind == MeasureKind.PERCENT) "Enter 0 to 100" else "Enter a number") }
            }
            missing && t.isBlank() -> {
                { Text("Not found on the sheet") }
            }
            else -> null
        }
        OutlinedTextField(
            value = t,
            onValueChange = { texts[m.id] = it },
            label = { Text(m.name) },
            singleLine = true,
            isError = bad,
            supportingText = support,
            suffix = {
                Text(
                    when (m.kind) {
                        MeasureKind.BODY_WEIGHT -> "kg"
                        MeasureKind.MASS -> if (BodyStats.massInLb(unit)) "lb" else "kg"
                        MeasureKind.PERCENT -> "%"
                        MeasureKind.NUMBER -> m.unitLabel ?: ""
                    },
                )
            },
            keyboardOptions = numeric,
            textStyle = Ex.type.body.copy(color = c.text),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Flick to today's weight. It waits, greyed, at the last reading until it's touched, so leaving it
 * alone still leaves the box empty. Stops every 0.1 kg or 0.2 lb.
 */
@Composable
private fun BodyWeightDial(valueKg: Double?, lastKg: Double?, unit: BodyWeightUnit, onPick: (Double) -> Unit) {
    val c = Ex.colors
    val stones = unit == BodyWeightUnit.STONE_POUNDS
    // Counted in tenths of a kilogram or fifths of a pound, so nothing drifts.
    val perUnit = if (stones) 5 else 10
    val from = if (stones) 40 else 20
    val count = (if (stones) 560 else 240) * perUnit + 1
    fun kgAt(i: Int): Double = (from + i / perUnit.toDouble()).let { if (stones) Units.lbToKg(it) else it }
    fun indexOf(kg: Double): Int = (((if (stones) Units.kgToLb(kg) else kg) - from) * perUnit).roundToInt().coerceIn(0, count - 1)
    val start = lastKg ?: if (stones) Units.lbToKg(154.0) else 70.0
    val index = indexOf(valueKg ?: start)
    ExCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RollingNumber(
                value = kgAt(index),
                text = Units.formatBodyWeight(kgAt(index), unit),
                color = if (valueKg != null) c.text else c.textMuted,
            )
            Dial(
                count = count,
                index = index,
                label = { i ->
                    val whole = from + i / perUnit
                    if (!stones) "$whole" else if (whole % 14 == 0) "${whole / 14} st" else "${whole % 14}"
                },
                describe = { Units.formatBodyWeight(kgAt(it), unit) },
                onIndex = { onPick(kgAt(it)) },
                description = "Body weight dial",
                spacing = if (stones) 12.dp else 9.dp,
                labelled = { it % perUnit == 0 },
                firmAt = lastKg?.let(::indexOf),
                grabAtOnce = false,
                active = valueKg != null,
                modifier = Modifier.plate(RoundedCornerShape(12.dp), c.surfaceRaised, Pane.RAISED),
            )
            MutedText(
                when {
                    valueKg == null && lastKg != null -> "Slide to set it. Last time ${Units.formatBodyWeight(lastKg, unit)}"
                    valueKg == null -> "Slide to set it, or type it below"
                    lastKg != null -> "Last time ${Units.formatBodyWeight(lastKg, unit)}"
                    else -> "Or type it below"
                },
            )
        }
    }
}

/** The photo beside the values, so each one can be checked before saving. */
@Composable
private fun ImportPanel(importing: Boolean, image: ImageBitmap?, problem: String?) {
    val c = Ex.colors
    ExCard {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "Your result sheet",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(220.dp),
            )
        }
        if (importing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = c.accent, modifier = Modifier.height(24.dp))
                Text("Reading the sheet\u2026", style = Ex.type.body, color = c.text)
            }
        } else if (problem != null) {
            Text(problem, style = Ex.type.body, color = c.danger)
        } else {
            Text("Check every value against the photo, then save.", style = Ex.type.body, color = c.text)
        }
    }
}
