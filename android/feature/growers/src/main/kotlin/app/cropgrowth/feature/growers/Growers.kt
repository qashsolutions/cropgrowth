package app.cropgrowth.feature.growers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.ui.ActionButton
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
fun GrowersScreen(store: Store, onOpen: (String) -> Unit, onAdd: () -> Unit, bottomBar: @Composable () -> Unit) {
    val tick by store.changes.collectAsState()
    val growers = remember(tick) { store.list(Kind.GROWER).sortedBy { it["G01"].lowercase() } }
    Page("Growers", bottomBar = bottomBar) {
        ActionButton("Add grower", AppIcons.Plus, onAdd)
        if (growers.isEmpty()) Hint("No growers yet. Add your first one.")
        for (g in growers) {
            val plots = store.list(Kind.PLOT, g.id).size
            RowCard(g["G01"], AppIcons.Pin to "${g["G02"]}, ${g["G03"]}, ${g["G04"]}", AppIcons.Leaf to if (plots == 1) "1 plot" else "$plots plots",
                status = if (g.synced) null else "Not synced", onClick = { onOpen(g.id) })
        }
    }
}

@Composable
fun AddGrowerScreen(store: Store, onBack: () -> Unit, onDone: (String) -> Unit) {
    RecordForm("Add grower", null, Fields.group("grower"), mapOf("G06" to "false"), "Save grower", onBack = onBack,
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
        SectionTitle(AppIcons.Leaf, "Plots")
        if (plots.isEmpty()) Hint("No plots yet. Add one in the field.")
        for (p in plots) Card {
            IconLine(AppIcons.Pin, "${p["P01"]} · ${p["P03"]} acres · ${p["P04"]} soil", bold = true)
            for (lot in store.list(Kind.LOT, p.id)) {
                val crop = Templates.CROP_LABEL[LotInfo.crop(store, lot)].orEmpty()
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
    RecordForm("Add plot", grower?.get("G01"), Fields.get("P01", "P03", "P04", "P05", "P06"), emptyMap(), "Save plot", onBack = onBack,
        check = { v ->
            buildMap {
                if (v["lat"].isNullOrBlank()) put("P02", "Mark the plot first.")
                if (store.list(Kind.PLOT, growerId).any { it["P01"].equals(v["P01"]?.trim(), ignoreCase = true) }) put("P01", "This grower has that name")
            }
        },
        extra = { values, set, problems ->
            SectionTitle(AppIcons.Pin, "Location")
            Hint("Stand in the plot. Then tap.")
            val done = values["acc"]?.toFloatOrNull()?.let { "Pin saved. GPS within ${it.toInt()} m." }
            GpsButton("Mark plot here", done) { fix -> set("lat", fix.lat.toString()); set("lng", fix.lng.toString()); set("acc", fix.accuracyM.toString()) }
            ErrorLine(problems["P02"])
        }) { values ->
        store.put(Kind.PLOT, store.newId(), growerId, values)
        onDone()
    }
}

