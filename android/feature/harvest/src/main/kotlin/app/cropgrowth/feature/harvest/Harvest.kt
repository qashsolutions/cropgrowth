package app.cropgrowth.feature.harvest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.AppIcons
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

@Composable
fun PickingScreen(store: Store, lotId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val lot = remember { store.get(lotId) } ?: return
    val number = remember { (store.list(Kind.PICKING, lotId).maxOfOrNull { it["H02"].toIntOrNull() ?: 0 } ?: 0) + 1 }
    RecordForm("Picking $number", LotInfo.title(store, lot), Fields.group("harvest", LotInfo.crop(store, lot)),
        mapOf("H01" to LotInfo.today().toString()), "Save picking", onBack = onBack) { values ->
        store.put(Kind.PICKING, store.newId(), lotId, values + ("H02" to number.toString()))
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
