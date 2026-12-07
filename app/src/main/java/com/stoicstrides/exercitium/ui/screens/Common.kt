package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Scrolling page with consistent side margins. Each tab keeps its own scroll position. */
@Composable
fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

private val ukDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
private val ukDateTime = DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm", Locale.UK)

fun formatBackupDate(millis: Long): String =
    if (millis <= 0) "on an unknown date"
    else "on " + Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(ukDateTime)

/** "Never", "Today", "Yesterday", "12 days ago (25 Nov 2026)". */
fun describeLastBackup(millis: Long?, today: LocalDate = LocalDate.now()): String {
    if (millis == null) return "Never backed up"
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0 -> "Last backup today"
        days == 1L -> "Last backup yesterday"
        else -> "Last backup $days days ago (${date.format(ukDate)})"
    }
}
