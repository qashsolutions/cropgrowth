package app.cropgrowth.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.templates.FieldDef

/**
 * A whole add-something screen: headline, fields from the spec, the save check (rule R7), one save button.
 * [extra] draws anything the field list cannot (GPS pin, a worked-out number). [check] adds screen-level problems.
 */
@Composable
fun RecordForm(
    title: String,
    subtitle: String?,
    fields: List<FieldDef>,
    initial: Map<String, String>,
    saveLabel: String,
    saveIcon: ImageVector = AppIcons.Check,
    onBack: () -> Unit,
    context: Map<String, String> = emptyMap(),
    choices: (Map<String, String>) -> Map<String, List<Pair<String, String>>> = { emptyMap() },
    check: (Map<String, String>) -> Map<String, String> = { emptyMap() },
    extra: @Composable (values: Map<String, String>, set: (String, String) -> Unit, problems: Map<String, String>) -> Unit = { _, _, _ -> },
    onSave: (Map<String, String>) -> Unit,
) {
    var values by remember { mutableStateOf(initial) }
    var problems by remember { mutableStateOf(emptyMap<String, String>()) }
    val set = { id: String, v: String -> values = values + (id to v); problems = problems - id }
    Page(title, onBack = onBack, backLabel = "Cancel", subtitle = subtitle) {
        FormFields(fields, values, problems, set, choices(values))
        extra(values, set, problems)
        if (problems.isNotEmpty()) ErrorLine("Fix the marked fields.")
        ActionButton(saveLabel, saveIcon, {
            val found = Rules.validate(fields, values, context) + check(values)
            problems = found
            if (found.isEmpty()) onSave(values.filterValues { it.isNotBlank() })
        })
    }
}
