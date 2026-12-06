package app.cropgrowth.feature.growers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.cropgrowth.core.data.Find
import app.cropgrowth.core.ui.SearchBox
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.data.corners
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.ErrorLine
import app.cropgrowth.core.ui.GpsButton
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.RecordForm
import app.cropgrowth.core.ui.RowCard
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.templates.Fields
import app.cropgrowth.templates.Templates
import java.time.Instant

@Composable
fun GrowersScreen(store: Store, onOpen: (String) -> Unit, onAdd: () -> Unit, onAddOrganiser: () -> Unit, bottomBar: @Composable () -> Unit, onOpenOrganiser: (String) -> Unit = {}) {
    val tick by store.changes.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val allGrowers = remember(tick) { store.list(Kind.GROWER).sortedBy { it["G01"].lowercase() } }
    val allOrganisers = remember(tick) { store.list(Kind.ORGANISER).sortedBy { it["O01"] } }
    val growers = allGrowers.filter { Find.matches(query, *Find.growerText(store, it)) }
    val organisers = allOrganisers.filter { Find.matches(query, *Find.organiserText(it)) }
    Page("Growers", bottomBar = bottomBar) {
        ActionButton("Add grower", AppIcons.Plus, onAdd)
        ActionButton("Add organiser", AppIcons.User, onAddOrganiser, primary = false)
        if (allGrowers.isEmpty()) Hint("No growers yet. Add your first one.")
        if (allGrowers.isNotEmpty() || allOrganisers.isNotEmpty()) SearchBox("Search growers", query) { query = it }
        if (query.isNotBlank() && growers.isEmpty() && organisers.isEmpty()) Hint("Nothing found.")
        for (g in growers) {
            val plots = store.list(Kind.PLOT, g.id).size
            RowCard(g["G01"], AppIcons.Pin to "${g["G02"]}, ${g["G03"]}, ${g["G04"]}", AppIcons.Leaf to if (plots == 1) "1 plot" else "$plots plots",
                status = if (g.synced) null else "Not synced", onClick = { onOpen(g.id) })
        }
        if (organisers.isNotEmpty()) {
            SectionTitle(AppIcons.User, "Organisers")
            for (o in organisers) RowCard("${o["O01"]} · ${o["O02"]}", AppIcons.Pin to "${o["O06"]}, ${o["O10"]}, ${o["O11"]}",
                AppIcons.Leaf to store.list(Kind.GROWER).count { it["G17"] == o.id }.let { if (it == 1) "1 grower" else "$it growers" }, status = if (o.synced) null else "Not synced",
                onClick = { onOpenOrganiser(o.id) })
        }
    }
}

/** One organiser: their growers, and every lot those growers have. */
@Composable
fun OrganiserDetailScreen(store: Store, organiserId: String, onBack: () -> Unit, onOpenGrower: (String) -> Unit, onOpenLot: (String) -> Unit) {
    val tick by store.changes.collectAsState()
    val o = remember(tick) { store.get(organiserId) } ?: return
    val growers = remember(tick) { store.list(Kind.GROWER).filter { it["G17"] == organiserId }.sortedBy { it["G01"].lowercase() } }
    val lots = remember(tick) { growers.flatMap { g -> store.list(Kind.PLOT, g.id).flatMap { p -> store.list(Kind.LOT, p.id) } } }
    Page("${o["O01"]} · ${o["O02"]}", onBack = onBack, backLabel = "Growers") {
        IconLine(AppIcons.Pin, "${o["O06"]}, ${o["O10"]}, ${o["O11"]}")
        if (o["O13"].isNotBlank()) IconLine(AppIcons.User, o["O13"])
        SectionTitle(AppIcons.User, if (growers.size == 1) "1 grower" else "${growers.size} growers")
        if (growers.isEmpty()) Hint("No growers yet for this organiser.")
        for (g in growers) RowCard(g["G01"], AppIcons.Pin to "${g["G02"]}, ${g["G03"]}, ${g["G04"]}",
            AppIcons.Leaf to store.list(Kind.PLOT, g.id).size.let { if (it == 1) "1 plot" else "$it plots" }, onClick = { onOpenGrower(g.id) })
        SectionTitle(AppIcons.Leaf, if (lots.size == 1) "1 lot" else "${lots.size} lots")
        if (lots.isEmpty()) Hint("No lots yet.")
        for (lot in lots) RowCard(LotInfo.title(store, lot), AppIcons.Leaf to "${Templates.label(LotInfo.crop(store, lot))} · ${lot["C11"]}",
            AppIcons.Calendar to "${lot["C01"]} ${lot["C02"]}", onClick = { onOpenLot(lot.id) })
    }
}
/** The organiser is the local contact for a group of growers. The officer keys in their details; they have no login. */
@Composable
fun AddOrganiserScreen(store: Store, onBack: () -> Unit, onDone: () -> Unit) {
    RecordForm("Add organiser", null, Fields.group("organiser"), emptyMap(), "Save organiser", onBack = onBack,
        check = { v -> if (store.list(Kind.ORGANISER).any { it["O01"] == v["O01"]?.trim() }) mapOf("O01" to "That code is taken") else emptyMap() }) { values ->
        store.put(Kind.ORGANISER, store.newId(), null, values.mapValues { it.value.trim() })
        onDone()
    }
}

@Composable
fun AddGrowerScreen(store: Store, onBack: () -> Unit, onDone: (String) -> Unit) {
    val organisers = remember { store.list(Kind.ORGANISER).sortedBy { it["O01"] }.map { it.id to "${it["O01"]} · ${it["O02"]}" } }
    RecordForm("Add grower", null, Fields.group("grower"), mapOf("G06" to "false"), "Save grower", onBack = onBack,
        choices = { mapOf("G17" to organisers) },
        check = { v -> if (!v["G08"].isNullOrBlank() && store.list(Kind.GROWER).any { it["G08"] == v["G08"]?.trim() }) mapOf("G08" to "That code is taken") else emptyMap() },
        extra = { _, _, _ -> Hint("Ask the grower first. Consent must be yes.") }) { values ->
        val id = store.newId()
        store.put(Kind.GROWER, id, null, values + ("G07" to Instant.now().toString()))
        onDone(id)
    }
}

@Composable
fun GrowerDetailScreen(store: Store, growerId: String, onBack: () -> Unit, onAddPlot: () -> Unit, onNewLot: (String) -> Unit, onOpenLot: (String) -> Unit) {
    val tick by store.changes.collectAsState()
    val grower = remember(tick) { store.get(growerId) } ?: return
    val plots = remember(tick) { store.list(Kind.PLOT, growerId) }
    Page(grower["G01"], onBack = onBack, backLabel = "Growers") {
        IconLine(AppIcons.Pin, "${grower["G02"]}, ${grower["G03"]}, ${grower["G04"]}")
        if (grower["G05"].isNotBlank()) IconLine(AppIcons.User, grower["G05"])
        if (grower["G08"].isNotBlank()) IconLine(AppIcons.Note, "Farmer code ${grower["G08"]}")
        store.get(grower["G17"])?.let { IconLine(AppIcons.User, "Organiser: ${it["O01"]} · ${it["O02"]}") }
        SectionTitle(AppIcons.Leaf, "Plots")
        if (plots.isEmpty()) Hint("No plots yet. Add one in the field.")
        for (p in plots) Card {
            IconLine(AppIcons.Pin, "${p["P01"]} · ${p["P03"]} acres · ${p["P04"]} soil", bold = true)
            for (lot in store.list(Kind.LOT, p.id)) {
                val crop = Templates.label(LotInfo.crop(store, lot))
                RowCard("${lot["C11"]} · $crop", AppIcons.Leaf to LotInfo.hybridName(store, lot), AppIcons.Calendar to "${lot["C01"]} ${lot["C02"]}", onClick = { onOpenLot(lot.id) })
            }
            ActionButton("New lot", AppIcons.Plus, { onNewLot(p.id) }, primary = false)
        }
        ActionButton("Add plot", AppIcons.Plus, onAddPlot)
    }
}

@Composable
fun AddPlotScreen(store: Store, growerId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val grower = remember { store.get(growerId) }
    RecordForm("Add plot", grower?.get("G01"), Fields.get("P01", "P03", "P04", "P05", "P06", "P08"), emptyMap(), "Save plot", onBack = onBack,
        check = { v ->
            buildMap {
                if (v["lat"].isNullOrBlank()) put("P02", "Mark the plot first.")
                val count = corners(v["boundary"].orEmpty()).size
                if (count in 1..2) put("P07", "Add 3 corners or more.")
                if (store.list(Kind.PLOT, growerId).any { it["P01"].equals(v["P01"]?.trim(), ignoreCase = true) }) put("P01", "This grower has that name")
            }
        },
        extra = { values, set, problems ->
            SectionTitle(AppIcons.Pin, "Location")
            Hint("Stand in the plot. Then tap.")
            val done = values["acc"]?.toFloatOrNull()?.let { "Pin saved. GPS within ${it.toInt()} m." }
            GpsButton("Mark plot here", done) { fix -> set("lat", fix.lat.toString()); set("lng", fix.lng.toString()); set("acc", fix.accuracyM.toString()) }
            ErrorLine(problems["P02"])
            // P07: walk the edge and tap at each corner. Optional; three corners or more make a boundary.
            SectionTitle(AppIcons.Flag, "Boundary · optional")
            val count = corners(values["boundary"].orEmpty()).size
            Hint("Walk the edge. Tap at each corner.")
            GpsButton("Add corner here", if (count == 0) null else if (count == 1) "1 corner saved" else "$count corners saved") { fix ->
                set("boundary", listOf(values["boundary"].orEmpty(), "${fix.lat},${fix.lng}").filter { it.isNotBlank() }.joinToString(";"))
            }
            // Rule R12: the area inside the corners, so the officer can compare it with the area the grower gave.
            Rules.boundaryAreaM2(corners(values["boundary"].orEmpty()))?.let { IconLine(AppIcons.Check, "Walked area: about ${Rules.areaIn(it, "acre")} acres", Palette.Green, bold = true) }
            ErrorLine(problems["P07"])
        }) { values ->
        store.put(Kind.PLOT, store.newId(), growerId, values)
        onDone()
    }
}

