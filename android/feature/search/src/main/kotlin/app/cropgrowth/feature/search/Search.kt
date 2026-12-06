package app.cropgrowth.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.cropgrowth.core.data.Find
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.RowCard
import app.cropgrowth.core.ui.SearchBox
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.templates.Templates

/** Most rows shown under one heading, so a short word does not flood the screen. */
private const val MOST = 20

/**
 * Search across everything on the phone: growers, organisers and lots. It reads the phone's own store,
 * so it works with no signal. It knows nothing about the other features; the app decides where a tap goes.
 */
@Composable
fun SearchScreen(store: Store, onOpenGrower: (String) -> Unit, onOpenOrganiser: (String) -> Unit, onOpenLot: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val tick by store.changes.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val growers = remember(tick, query) { store.list(Kind.GROWER).filter { Find.matches(query, *Find.growerText(store, it)) }.sortedBy { it["G01"].lowercase() } }
    val organisers = remember(tick, query) { store.list(Kind.ORGANISER).filter { Find.matches(query, *Find.organiserText(it)) }.sortedBy { it["O01"] } }
    val lots = remember(tick, query) { store.list(Kind.LOT).filter { Find.matches(query, *Find.lotText(store, it)) }.sortedBy { it["C11"] } }
    Page("Search", bottomBar = bottomBar) {
        SearchBox("Search everything", query) { query = it }
        if (query.isBlank()) { Hint("Type a name, village, code or lot ID."); return@Page }
        if (growers.isEmpty() && organisers.isEmpty() && lots.isEmpty()) Hint("Nothing found.")
        if (lots.isNotEmpty()) {
            SectionTitle(AppIcons.Leaf, "Lots · ${lots.size}")
            for (lot in lots.take(MOST)) RowCard(LotInfo.title(store, lot), AppIcons.Leaf to "${Templates.label(LotInfo.crop(store, lot))} · ${lot["C11"]}",
                AppIcons.Pin to (LotInfo.grower(store, lot)?.let { "${it["G02"]}, ${it["G03"]}" } ?: ""), onClick = { onOpenLot(lot.id) })
            if (lots.size > MOST) Hint("First $MOST shown. Type more to narrow it.")
        }
        if (growers.isNotEmpty()) {
            SectionTitle(AppIcons.User, "Growers · ${growers.size}")
            for (g in growers.take(MOST)) RowCard(g["G01"], AppIcons.Pin to "${g["G02"]}, ${g["G03"]}, ${g["G04"]}",
                if (g["G08"].isNotBlank()) AppIcons.Note to "Farmer code ${g["G08"]}" else null, onClick = { onOpenGrower(g.id) })
            if (growers.size > MOST) Hint("First $MOST shown. Type more to narrow it.")
        }
        if (organisers.isNotEmpty()) {
            SectionTitle(AppIcons.User, "Organisers · ${organisers.size}")
            for (o in organisers.take(MOST)) RowCard("${o["O01"]} · ${o["O02"]}", AppIcons.Pin to "${o["O06"]}, ${o["O10"]}, ${o["O11"]}", onClick = { onOpenOrganiser(o.id) })
            if (organisers.size > MOST) Hint("First $MOST shown. Type more to narrow it.")
        }
    }
}
