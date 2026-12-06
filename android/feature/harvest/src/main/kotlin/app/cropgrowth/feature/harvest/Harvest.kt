package app.cropgrowth.feature.harvest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.QC
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.ChoiceField
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.RecordForm
import app.cropgrowth.templates.Fields

/** Moves the lot's status forward on the phone (rule R9). The server does the same when the row arrives. */
private fun advance(store: Store, lotId: String, event: String) {
    val lot = store.get(lotId) ?: return
    val next = Rules.nextStatus(lot["status"].ifBlank { "active" }, event)
    if (next != lot["status"]) store.put(Kind.LOT, lot.id, lot.parentId, lot.values + ("status" to next), synced = lot.synced)
}

/** 75.0 reads as 75; 66.7 stays as it is. */
private fun showScore(d: Double) = if (d == Math.floor(d)) d.toInt().toString() else d.toString()

@Composable
fun PickingScreen(store: Store, lotId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val lot = remember { store.get(lotId) } ?: return
    val number = remember { (store.list(Kind.PICKING, lotId).maxOfOrNull { it["H02"].toIntOrNull() ?: 0 } ?: 0) + 1 }
    // The company's own quality checks, in the admin's order (rule R18). With none on the phone yet,
    // the old single Good, Fair or Poor question (H05) is asked instead.
    val checks = remember { store.list(Kind.CHECK).filter { it["active"] == "true" }.sortedBy { it["sort"].toIntOrNull() ?: 0 } }
    val weights = remember { checks.associate { (QC + it.id) to (it["weight"].toIntOrNull() ?: 0) } }
    val fields = Fields.group("harvest", LotInfo.crop(store, lot)).filter { it.id != "H07" && (checks.isEmpty() || it.id != "H05") }
    RecordForm("Picking $number", LotInfo.title(store, lot), fields,
        mapOf("H01" to LotInfo.today().toString()), "Save picking", onBack = onBack,
        check = { v -> checks.filter { v[QC + it.id].isNullOrBlank() }.associate { (QC + it.id) to "Needed" } },
        extra = { values, set, problems ->
            if (checks.isNotEmpty()) SectionTitle(AppIcons.Check, "Quality checks")
            for (c in checks) {
                ChoiceField(c["label"], listOf("Good" to "Good", "Fair" to "Fair", "Poor" to "Poor"), values[QC + c.id].orEmpty(), problems[QC + c.id], { set(QC + c.id, it) })
                if (c["hint"].isNotBlank()) Hint(c["hint"])
            }
            Rules.qualityScore(weights, values.filterKeys { it.startsWith(QC) })?.let { IconLine(AppIcons.Scale, "Quality score ${showScore(it)} of 100", Palette.Green, bold = true) }
        }) { values ->
        val score = Rules.qualityScore(weights, values.filterKeys { it.startsWith(QC) })
        store.put(Kind.PICKING, store.newId(), lotId, values + ("H02" to number.toString()) + (score?.let { mapOf("H08" to it.toString()) } ?: emptyMap()))
        advance(store, lotId, "picking")
        onDone()
    }
}

@Composable
fun ReceiptScreen(store: Store, lotId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val lot = remember { store.get(lotId) } ?: return
    // The goal is the pre-harvest estimate (PH02) from the newest visit that has one.
    val estimate = remember { LotInfo.visits(store, lotId).firstOrNull { it["PH02"].isNotBlank() }?.get("PH02")?.toDoubleOrNull() }
    RecordForm("Seed receipt", LotInfo.title(store, lot), Fields.group("receipt", LotInfo.crop(store, lot)),
        mapOf("R03" to LotInfo.today().toString()), "Save receipt", onBack = onBack,
        extra = { values, _, _ ->
            val got = values["R01"]?.toDoubleOrNull()
            if (estimate == null) Hint("No yield estimate was recorded.")
            else if (got != null) Rules.yieldPct(got, estimate)?.let { IconLine(AppIcons.Scale, "$it% of the ${estimate.toString().removeSuffix(".0")} kg goal", Palette.Green, bold = true) }
        }) { values ->
        store.put(Kind.RECEIPT, store.newId(), lotId, values)
        advance(store, lotId, "receipt")
        onDone()
    }
}
