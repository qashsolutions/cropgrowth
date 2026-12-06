package app.cropgrowth.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import app.cropgrowth.templates.Fields
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cropgrowth.templates.FieldDef
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Draws a form straight from spec/fields.csv. A new field in that file shows up here
 * with no screen change. [choices] gives the options for "ref" fields: id -> label.
 */
@Composable
fun FormFields(
    fields: List<FieldDef>,
    values: Map<String, String>,
    problems: Map<String, String>,
    onChange: (String, String) -> Unit,
    choices: Map<String, List<Pair<String, String>>> = emptyMap(),
    readOnly: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (f in fields) {
            val label = f.name + if (f.mandatory) "" else " · optional"
            val value = values[f.id].orEmpty()
            val error = problems[f.id]
            val set = { v: String -> if (!readOnly) onChange(f.id, v) }
            // The field, then its plain-words help if the name is a farming term (spec/help.csv).
            Column { FormField(f, label, value, error, set, choices, readOnly); Fields.help(f.id)?.let { HelpLine(it) } }
        }
    }
}

/** A small "What is this?" under a field. A tap opens one or two plain sentences; another tap closes them. */
@Composable
fun HelpLine(text: String) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    Column {
        TextButton(onClick = { open = !open }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
            Icon(AppIcons.Help, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (open) "Hide help" else "What is this?", style = MaterialTheme.typography.bodySmall)
        }
        if (open) Hint(text)
    }
}

@Composable
private fun FormField(f: FieldDef, label: String, value: String, error: String?, set: (String) -> Unit, choices: Map<String, List<Pair<String, String>>>, readOnly: Boolean) {
    when (f.type) {
        "enum" -> ChoiceField(label, f.options.map { it to it }, value, error, set)
        "ref" -> ChoiceField(label, choices[f.id].orEmpty(), value, error, set, emptyText = "None on the list yet.")
        "bool" -> ChoiceField(label, listOf("true" to "Yes", "false" to "No"), value, error, set)
        "date" -> DateField(label, value, error, set)
        "photo" -> PhotoField(label, value, single = false, error = error, onChange = set)
        "number" -> TextInput(label, value, error, set, KeyboardType.Decimal, readOnly)
        "int" -> TextInput(label, value, error, set, KeyboardType.Number, readOnly)
        "text", "ratio" -> TextInput(label, value, error, set, if (f.validation == "10 digits") KeyboardType.Phone else KeyboardType.Text, readOnly, hint = if (f.type == "ratio") "Like 4:1" else null)
        else -> Unit   // location, polygon and datetime are captured by the screen itself
    }
}

@Composable
fun TextInput(label: String, value: String, error: String?, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, readOnly: Boolean = false, hint: String? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, isError = error != null, readOnly = readOnly,
        supportingText = (error ?: hint)?.let { { Text(it) } }, singleLine = keyboard != KeyboardType.Text || label.length < 30,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth(),
    )
}

/** The search box at the top of a list. What to match is the screen's business; this only takes the words. */
@Composable
fun SearchBox(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(60)) }, label = { Text(label) }, singleLine = true,
        leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(20.dp)) }, modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceField(label: String, options: List<Pair<String, String>>, value: String, error: String?, onChange: (String) -> Unit, emptyText: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (options.isEmpty() && emptyText != null) Hint(emptyText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((id, text) in options) FilterChip(
                selected = value == id, onClick = { onChange(id) }, label = { Text(text) },
                leadingIcon = if (value == id) { { Icon(AppIcons.Check, null, Modifier.size(16.dp)) } } else null,
            )
        }
        ErrorLine(error)
    }
}

private val SHOWN: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
fun showDate(iso: String): String = runCatching { LocalDate.parse(iso.take(10)).format(SHOWN) }.getOrDefault(iso)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, error: String?, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        ActionButton(if (value.isBlank()) "Pick a date" else showDate(value), AppIcons.Calendar, { open = true }, primary = false)
        ErrorLine(error)
    }
    if (open) {
        val start = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
        val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text("Use this date") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}
