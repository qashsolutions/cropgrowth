package app.cropgrowth.feature.visits

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import app.cropgrowth.core.data.Find
import app.cropgrowth.core.ui.SearchBox
import androidx.compose.runtime.setValue
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Record
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.ChoiceField
import app.cropgrowth.core.ui.ErrorLine
import app.cropgrowth.core.ui.FormFields
import app.cropgrowth.core.ui.GpsButton
import app.cropgrowth.core.ui.HelpLine
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.PhotoField
import app.cropgrowth.core.ui.RowCard
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.core.ui.TextInput
import app.cropgrowth.core.ui.showDate
import app.cropgrowth.templates.Fields
import app.cropgrowth.templates.Templates
import java.time.Instant
import java.time.LocalDate

/** Home screen: who to visit, late ones first (rule R4). */
@Composable
fun VisitsScreen(store: Store, onOpenLot: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val tick by store.changes.collectAsState()
    val today = LotInfo.today()
    val rows = remember(tick) {
        store.list(Kind.LOT).filter { it["status"].ifBlank { "active" } in setOf("active", "harvested") }
            .map { it to LotInfo.nextDue(store, it) }.sortedBy { it.second }
    }
    // An officer covers several districts, organisers and crops. Search and three filters cut the list down.
    var query by rememberSaveable { mutableStateOf("") }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var district by rememberSaveable { mutableStateOf("") }
    var organiser by rememberSaveable { mutableStateOf("") }
    var crop by rememberSaveable { mutableStateOf("") }
    val shown = rows.filter { (lot, _) ->
        val g = LotInfo.grower(store, lot)
        (district.isEmpty() || g?.get("G03") == district) && (organiser.isEmpty() || g?.get("G17") == organiser) &&
            (crop.isEmpty() || LotInfo.crop(store, lot) == crop) && Find.matches(query, *Find.lotText(store, lot))
    }
    val late = shown.filter { Rules.overdue(today, it.second) }
    val week = shown.filter { !Rules.overdue(today, it.second) && !it.second.isAfter(today.plusDays(7)) }
    val later = shown.filter { it.second.isAfter(today.plusDays(7)) }

    @Composable
    fun row(lot: Record, due: LocalDate) {
        val crop = Templates.label(LotInfo.crop(store, lot))
        val stage = Templates.STAGE_LABEL[LotInfo.suggestedStage(store, lot)].orEmpty()
        val isLate = Rules.overdue(today, due)
        val days = Rules.daysLate(today, due)
        RowCard(LotInfo.title(store, lot), AppIcons.Leaf to "$crop · ${lot["C11"]} · $stage", AppIcons.Pin to (LotInfo.grower(store, lot)?.let { "${it["G02"]}, ${it["G04"]}" } ?: ""),
            status = if (isLate) (if (days == 1) "1 day late" else "$days days late") else if (due == today) "Today" else showDate(due.toString()),
            warn = isLate, onClick = { onOpenLot(lot.id) })
    }
    Page("Visits", bottomBar = bottomBar) {
        if (rows.isEmpty()) Hint("No lots yet. Add a grower, a plot, then a lot.")
        else {
            SearchBox("Search visits", query) { query = it }
            val on = listOf(district, organiser, crop).count { it.isNotEmpty() }
            ActionButton(if (on == 0) "Filter" else "Filter · $on on", AppIcons.Filter, { filtering = !filtering }, primary = false)
            if (filtering) Card {
                val growers = rows.mapNotNull { LotInfo.grower(store, it.first) }
                val all = listOf("" to "All")
                ChoiceField("District", all + growers.map { it["G03"] }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }, district, null, { district = it })
                ChoiceField("Organiser", all + growers.mapNotNull { store.get(it["G17"]) }.distinctBy { it.id }.sortedBy { it["O01"] }.map { it.id to "${it["O01"]} · ${it["O02"]}" }, organiser, null, { organiser = it })
                ChoiceField("Crop", all + rows.map { LotInfo.crop(store, it.first) }.distinct().map { it to Templates.label(it) }.sortedBy { it.second }, crop, null, { crop = it })
            }
            if (shown.isEmpty()) Hint("No lots match.")
        }
        if (late.isNotEmpty()) { SectionTitle(AppIcons.Alert, "Late · ${late.size}"); late.forEach { row(it.first, it.second) } }
        if (week.isNotEmpty()) { SectionTitle(AppIcons.Calendar, "This week · ${week.size}"); week.forEach { row(it.first, it.second) } }
        if (later.isNotEmpty()) { SectionTitle(AppIcons.Clock, "Later · ${later.size}"); later.forEach { row(it.first, it.second) } }
    }
}

private val COMMON = Fields.get("V07", "V08", "V09", "V10", "V11")
private val NOTE = Fields.group("note").filter { it.id != "CN03" }

/** One weekly visit. The form shows only the fields for the chosen stage. */
@Composable
fun VisitScreen(store: Store, lotId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val lot = remember { store.get(lotId) } ?: return
    val plot = remember { LotInfo.plot(store, lot) }
    val crop = remember { LotInfo.crop(store, lot) }
    val suggested = remember { LotInfo.suggestedStage(store, lot) }
    val tolerance = remember { LotInfo.gpsToleranceM(store, lot) }
    var values by remember { mutableStateOf(mapOf("V03" to suggested, "X04" to lot["sample_plants"].ifBlank { Templates.samplePlants.toString() })) }
    var problems by remember { mutableStateOf(emptyMap<String, String>()) }
    val set = { id: String, v: String -> values = values + (id to v); problems = problems - id }
    val stage = values["V03"].orEmpty()
    val stageFields = Fields.group(Templates.visitGroup(stage), crop)
    val day = LotInfo.day(lot)

    // Rule R8: how far the check-in is from the plot pin.
    val distance = run {
        val a = values["lat"]?.toDoubleOrNull(); val b = values["lng"]?.toDoubleOrNull()
        val c = plot?.get("lat")?.toDoubleOrNull(); val d = plot?.get("lng")?.toDoubleOrNull()
        if (a != null && b != null && c != null && d != null) Rules.distanceM(a, b, c, d) else null
    }

    Page("New visit", onBack = onBack, backLabel = "Cancel", subtitle = LotInfo.title(store, lot)) {
        GpsButton("Check in here", distance?.let { if (Rules.onSite(it, tolerance)) "On site" else "About ${it.toInt()} m from the pin" }
            ?: values["lat"]?.let { "Location saved" }) { fix ->
            set("lat", fix.lat.toString()); set("lng", fix.lng.toString()); set("acc", fix.accuracyM.toString())
        }
        if (distance != null && !Rules.onSite(distance, tolerance)) IconLine(AppIcons.Alert, "You look away from the plot. It will be flagged.", Palette.Warn)
        ErrorLine(problems["V02"])

        Card {
            ChoiceField("Stage", Templates.stageOrder(crop).map { it to Templates.STAGE_LABEL.getValue(it) }, stage, problems["V03"], { set("V03", it) })
            Hint(if (day == null) "Day 0 is not set yet." else "Day $day. Change the stage if needed.")
            if (Rules.overrideNeedsReason(stage, suggested)) TextInput("Why this stage?", values["V04"].orEmpty(), problems["V04"], { set("V04", it) })
        }
        ChoiceField("Crop condition", listOf("Good", "Fair", "Poor").map { it to it }, values["V05"].orEmpty(), problems["V05"], { set("V05", it) })
        Fields.help("V05")?.let { HelpLine(it) }
        PhotoField("Your selfie", values["V12"].orEmpty(), single = true, error = problems["V12"]) { set("V12", it) }
        PhotoField("Photos · 1 or more", values["V06"].orEmpty(), single = false, error = problems["V06"]) { set("V06", it) }

        if (stageFields.isNotEmpty()) {
            SectionTitle(AppIcons.Leaf, if (stage == "harvest") "Plow down" else Templates.STAGE_LABEL[stage].orEmpty())
            FormFields(stageFields, values, problems, set)
            // Rule R5, shown as the officer types.
            val tagged = values["X05"]?.toIntOrNull(); val setCount = values["X06"]?.toIntOrNull()
            if (stage == "crossing" && tagged != null && setCount != null) Rules.fruitSetPct(tagged, setCount)?.let { IconLine(AppIcons.Check, "Fruit set $it%", Palette.Green, bold = true) }
        }
        SectionTitle(AppIcons.List, "Other checks")
        FormFields(COMMON, values, problems, set)
        SectionTitle(AppIcons.Note, "Note · optional")
        FormFields(NOTE, values, problems, set)

        if (problems.isNotEmpty()) ErrorLine("Fix the marked fields.")
        ActionButton("Save visit", AppIcons.Check, {
            // Rule R7: every mandatory field for this stage must be filled and valid.
            val found = LinkedHashMap(Rules.validate(Fields.get("V05", "V06", "V12") + stageFields + COMMON, values))
            if (values["lat"].isNullOrBlank()) found["V02"] = "Check in first."
            if (Rules.overrideNeedsReason(stage, suggested) && values["V04"].isNullOrBlank()) found["V04"] = "Needed"
            if (!values["CN02"].isNullOrBlank() && values["CN01"].isNullOrBlank()) found["CN01"] = "Pick a category"
            problems = found
            if (found.isEmpty()) {
                val id = store.newId()
                // Keep only this stage's fields, so a changed stage leaves nothing behind.
                val allowed = (Fields.get("V05", "V06", "V12") + stageFields + COMMON).map { it.id }.toSet() + setOf("V03", "V04", "lat", "lng", "acc")
                val keep = values.filterValues { it.isNotBlank() }.filterKeys { it in allowed } +
                    mapOf("V01" to Instant.now().toString(), "suggested" to suggested) +
                    (distance?.let { mapOf("on_site" to Rules.onSite(it, tolerance).toString()) } ?: emptyMap())
                store.put(Kind.VISIT, id, lotId, if (Rules.overrideNeedsReason(stage, suggested)) keep else keep - "V04")
                if (!values["CN02"].isNullOrBlank()) store.put(Kind.NOTE, store.newId(), id, mapOf("CN01" to values["CN01"].orEmpty(), "CN02" to values["CN02"].orEmpty()))
                // Day 0 comes from the transplant (N03) or sowing (S01) date, the first time it is recorded.
                val day0 = values[Templates.template(crop).day0Field]
                if (!day0.isNullOrBlank() && lot["day0"].isBlank()) {
                    val extra = if (lot.synced) mapOf("day0" to day0, "day0_push" to "1") else mapOf("day0" to day0)
                    store.put(Kind.LOT, lot.id, lot.parentId, lot.values + extra, synced = lot.synced)
                }
                onDone()
            }
        })
    }
}
