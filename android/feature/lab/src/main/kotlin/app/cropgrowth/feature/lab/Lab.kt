package app.cropgrowth.feature.lab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.RecordForm
import app.cropgrowth.core.ui.RowCard
import app.cropgrowth.core.ui.showDate
import app.cropgrowth.templates.Fields

/** Officers see the result. Only an owner or admin may enter one (the server enforces this too). */
@Composable
fun LabScreen(store: Store, lotId: String, role: String?, onBack: () -> Unit, onDone: () -> Unit) {
    val tick by store.changes.collectAsState()
    val lot = remember(tick) { store.get(lotId) } ?: return
    val results = remember(tick) { store.list(Kind.LAB, lotId) }
    if (results.isEmpty() && (role == "owner" || role == "admin")) {
        RecordForm("Lab result", LotInfo.title(store, lot), Fields.group("lab"), mapOf("L04" to LotInfo.today().toString()), "Save result", AppIcons.Flask, onBack = onBack) { values ->
            store.put(Kind.LAB, store.newId(), lotId, values)
            val next = Rules.nextStatus(lot["status"].ifBlank { "active" }, "lab")
            store.put(Kind.LOT, lot.id, lot.parentId, lot.values + ("status" to next), synced = lot.synced)
            onDone()
        }
        return
    }
    Page("Lab result", onBack = onBack, subtitle = LotInfo.title(store, lot)) {
        if (results.isEmpty()) Hint("No result yet. Your admin adds it.")
        for (r in results) RowCard(r["L03"], AppIcons.Flask to "Germination ${r["L01"]}% · Purity ${r["L02"]}%", AppIcons.Calendar to showDate(r["L04"]), status = if (r.synced) "Synced" else "Waiting", warn = r["L03"] == "Fail")
    }
}
