package com.hephaestus.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.FileSearch
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

/** Search box for names and dates, with a calendar for picking a range of [days]. */
@Composable
fun SearchBar(query: String, onQueryChange: (String) -> Unit, days: LongRange?, onDaysChange: (LongRange?) -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var pickingDates by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Name or date, e.g. june 2024") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear text")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            IconButton(onClick = { pickingDates = true }) {
                Icon(Icons.Outlined.DateRange, contentDescription = "Pick dates")
            }
        }
        if (days != null) {
            InputChip(
                selected = true,
                onClick = { onDaysChange(null) },
                label = { Text(formatDays(days)) },
                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Clear dates") },
            )
        }
    }

    if (pickingDates) {
        DaysDialog(days, onDismiss = { pickingDates = false }) {
            pickingDates = false
            onDaysChange(it)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaysDialog(days: LongRange?, onDismiss: () -> Unit, onPick: (LongRange) -> Unit) {
    // The picker works in UTC midnights, which are exactly our day numbers.
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = days?.let { it.first * FileSearch.DAY_MS },
        initialSelectedEndDateMillis = days?.let { it.last * FileSearch.DAY_MS },
    )
    val start = state.selectedStartDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = start != null,
                onClick = {
                    if (start != null) {
                        val first = start / FileSearch.DAY_MS
                        // Only one day picked: search just that day.
                        onPick(first..(state.selectedEndDateMillis?.div(FileSearch.DAY_MS) ?: first))
                    }
                },
            ) { Text("Search") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state, Modifier.weight(1f), title = null, showModeToggle = false)
    }
}

private fun formatDays(days: LongRange): String {
    val format = DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }
    fun text(day: Long) = format.format(Date(day * FileSearch.DAY_MS))
    return if (days.first == days.last) text(days.first) else "${text(days.first)} – ${text(days.last)}"
}
