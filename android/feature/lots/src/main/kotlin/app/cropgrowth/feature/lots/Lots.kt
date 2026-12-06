package app.cropgrowth.feature.lots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Record
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.DateField
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.RecordForm
import app.cropgrowth.core.ui.RowCard
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.core.ui.showDate
import app.cropgrowth.templates.Fields
import app.cropgrowth.templates.Templates

private val LOT_FIELDS = Fields.get("C01", "C02", "C03", "C04", "C05", "C06", "C07", "C08", "C12", "C09", "C10")

@Composable
fun NewLotScreen(store: Store, plotId: String, onBack: () -> Unit, onDone: (String) -> Unit) {
    val plot = remember { store.get(plotId) }
    val grower = remember { plot?.parentId?.let(store::get) }
    val hybrids = remember { store.list(Kind.HYBRID) }
    RecordForm("New lot", listOfNotNull(grower?.get("G01"), plot?.get("P01")).joinToString(" · "), LOT_FIELDS,
        mapOf("C02" to LotInfo.today().year.toString(), "C09" to plot?.get("P03").orEmpty()), "Start lot", onBack = onBack,
        context = mapOf("P03" to plot?.get("P03").orEmpty()),
        choices = { v ->
            val crop = Templates.cropKey(v["C03"].orEmpty())
            val parents = store.list(Kind.PARENT_LOT, v["C04"].orEmpty().ifBlank { "none" })
            mapOf(
                "C04" to hybrids.filter { it["crop"] == crop }.map { it.id to it["name"] },
                "C05" to parents.filter { it["kind"] == "female" }.map { it.id to it["lot_number"] },
                "C06" to parents.filter { it["kind"] == "male" }.map { it.id to it["lot_number"] },
            )
        },
        extra = { values, set, _ ->
            DateField(if (Templates.firstStage(Templates.cropKey(values["C03"].orEmpty())) == "sowing") "Sowing date · optional" else "Transplant date · optional", values["day0"].orEmpty(), null) { set("day0", it) }
            Hint("Stage days start from this date. You can add it later.")
            if (hybrids.isEmpty()) Hint("No hybrids yet. Sync, or ask your admin.")
        }) { values ->
        val crop = Templates.cropKey(values["C03"].orEmpty())
        val id = store.newId()
        // C11 Lot ID (rule R11): built from the company's codes when all are present, else the short form.
        val year = values["C02"].orEmpty()
        val farmNumber = store.list(Kind.PLOT, plot?.parentId).indexOfFirst { it.id == plotId } + 1
        val code = Rules.lotId(Templates.SEASON_CODE[values["C01"]], year, Templates.CROP_CODE[crop], store.get(values["C04"].orEmpty())?.get("code").orEmpty(),
            grower?.get("G17")?.let(store::get)?.get("O01").orEmpty(), grower?.get("G08").orEmpty(), farmNumber)
            ?: Rules.shortLotId(crop, year, id)
        store.put(Kind.LOT, id, plotId, values + mapOf("C03" to crop, "C11" to code, "status" to "active", "sample_plants" to Templates.samplePlants.toString()))
        onDone(id)
    }
}

/** Fruit set from the newest visit that counted flowers (rule R5). */
private fun fruitSet(visits: List<Record>): Double? =
    visits.firstOrNull { it["X05"].isNotBlank() }?.let { Rules.fruitSetPct(it["X05"].toDoubleOrNull()?.toInt() ?: 0, it["X06"].toDoubleOrNull()?.toInt() ?: 0) }

@Composable
fun LotDetailScreen(
    store: Store, lotId: String, role: String?, onBack: () -> Unit,
    onVisit: () -> Unit, onPicking: () -> Unit, onReceipt: () -> Unit, onLab: () -> Unit, onReceiptOpen: (String) -> Unit = {},
) {
    val tick by store.changes.collectAsState()
    val lot = remember(tick) { store.get(lotId) } ?: return
    val visits = remember(tick) { LotInfo.visits(store, lotId) }
    val pickings = remember(tick) { store.list(Kind.PICKING, lotId) }
    val receipts = remember(tick) { store.list(Kind.RECEIPT, lotId) }
    val labs = remember(tick) { store.list(Kind.LAB, lotId) }
    val crop = LotInfo.crop(store, lot)
    val today = LotInfo.today()
    val due = LotInfo.nextDue(store, lot)
    val day = LotInfo.day(lot)
    val stage = LotInfo.suggestedStage(store, lot)

    Page(lot["C11"], onBack = onBack, subtitle = LotInfo.title(store, lot)) {
        Card {
            IconLine(AppIcons.Leaf, "${Templates.label(crop)} · ${LotInfo.hybridName(store, lot)} · ${lot["C01"]} ${lot["C02"]}", bold = true)
            IconLine(AppIcons.Clock, if (day == null) "Day 0 not set yet" else "Day $day · ${Templates.STAGE_LABEL[stage]}")
            if (Rules.overdue(today, due)) IconLine(AppIcons.Alert, "Visit ${Rules.daysLate(today, due)} days late", Palette.Warn, bold = true)
            else IconLine(AppIcons.Calendar, "Next visit ${showDate(due.toString())}")
            fruitSet(visits)?.let { IconLine(AppIcons.Check, "Fruit set $it%") }
            // Rule R13: the dates ahead, worked out from day 0 and the stage days.
            val day0Date = LotInfo.dateOf(lot["day0"])
            val stages = LotInfo.stages(store, lot)
            val firstPick = visits.firstOrNull { it["PH03"].isNotBlank() }?.let { LotInfo.dateOf(it["PH03"]) }
            Rules.stageStarts(day0Date, stages).filter { it.value.isAfter(today) }.entries.firstOrNull()?.let {
                IconLine(AppIcons.Next, "${Templates.STAGE_LABEL[it.key] ?: it.key} from ${showDate(it.value.toString())}")
            }
            Rules.harvestWindow(day0Date, stages, firstPick)?.let { IconLine(AppIcons.Scale, "Harvest ${showDate(it.first.toString())} to ${showDate(it.second.toString())}") }
            IconLine(AppIcons.Flag, "Status: ${lot["status"].ifBlank { "active" }}")
            if (!lot.synced) IconLine(AppIcons.Sync, "Not synced yet")
        }
        if (day == null) {
            DateField(if (Templates.firstStage(crop) == "sowing") "Sowing date" else "Transplant date", "", null) {
                val extra = if (lot.synced) mapOf("day0" to it, "day0_push" to "1") else mapOf("day0" to it)
                store.put(Kind.LOT, lot.id, lot.parentId, lot.values + extra, synced = lot.synced)
            }
            Hint("Stage days start from this date.")
        }
        ActionButton("New visit", AppIcons.Plus, onVisit)
        ActionButton("Record picking", AppIcons.Scale, onPicking, primary = false)
        ActionButton("Seed receipt", AppIcons.Note, onReceipt, primary = false)
        if (labs.isNotEmpty() || role == "owner" || role == "admin") ActionButton("Lab result", AppIcons.Flask, onLab, primary = false)

        SectionTitle(AppIcons.Calendar, "Visits")
        if (visits.isEmpty()) Hint("No visits yet.")
        for (v in visits) RowCard(
            showDate(v["V01"]), AppIcons.Leaf to "${Templates.STAGE_LABEL[v["V03"]] ?: v["V03"]} · ${v["V05"]}",
            if (v["on_site"] == "false") AppIcons.Alert to "Away from the plot pin" else null,
            status = if (v.synced) "Synced" else "Waiting",
        )
        if (pickings.isNotEmpty()) {
            SectionTitle(AppIcons.Scale, "Pickings")
            for (p in pickings.sortedBy { it["H02"].toIntOrNull() ?: 0 }) RowCard("Picking ${p["H02"]}", AppIcons.Calendar to showDate(p["H01"]), AppIcons.Scale to "${p["H03"]} kg fruit" + (p["H08"].toDoubleOrNull()?.let { " · Quality ${if (it == Math.floor(it)) it.toInt().toString() else it.toString()}" } ?: ""),
                status = if (p.synced) "Synced" else "Waiting")
        }
        for (r in receipts) {
            SectionTitle(AppIcons.Note, "Seed received")
            RowCard("${r["R01"]} kg seed", AppIcons.Calendar to showDate(r["R03"]), AppIcons.Pin to r["R06"], status = if (r.synced) "Synced" else "Waiting", onClick = { onReceiptOpen(r.id) })
        }
    }
}
