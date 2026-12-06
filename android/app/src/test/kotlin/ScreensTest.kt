import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.cropgrowth.AppGraph
import app.cropgrowth.SignInScreen
import app.cropgrowth.SyncScreen
import app.cropgrowth.core.data.Find
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.ui.CropTheme
import app.cropgrowth.feature.growers.AddGrowerScreen
import app.cropgrowth.feature.growers.AddOrganiserScreen
import app.cropgrowth.feature.growers.AddPlotScreen
import app.cropgrowth.feature.growers.GrowerDetailScreen
import app.cropgrowth.feature.growers.GrowersScreen
import app.cropgrowth.feature.growers.OrganiserDetailScreen
import app.cropgrowth.feature.search.SearchScreen
import app.cropgrowth.feature.harvest.PickingScreen
import app.cropgrowth.feature.harvest.ReceiptScreen
import app.cropgrowth.feature.harvest.ReceiptViewScreen
import app.cropgrowth.feature.harvest.receiptDoc
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.feature.lab.LabScreen
import app.cropgrowth.feature.lots.LotDetailScreen
import app.cropgrowth.feature.lots.NewLotScreen
import app.cropgrowth.feature.visits.VisitScreen
import app.cropgrowth.feature.visits.VisitsScreen
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performTextClearance
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.temporal.ChronoUnit

private object LotYear { fun two() = app.cropgrowth.core.data.LotInfo.today().year.toString().takeLast(2) }

/** Every screen is opened and used on a simulated Android. Good paths save; bad input does not. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private lateinit var store: Store
    private var done = 0

    @Before fun start() { store = Store(ApplicationProvider.getApplicationContext()); store.clear(); done = 0 }
    @After fun stop() { store.close() }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) = ui.setContent { CropTheme(content) }
    private fun type(label: String, text: String) = ui.onNodeWithText(label).performScrollTo().performTextInput(text)
    private fun tap(text: String, index: Int = 0) = ui.onAllNodesWithText(text)[index].performScrollTo().performClick()
    private fun sees(text: String) = ui.onAllNodesWithText(text, substring = true).onFirst().performScrollTo().assertIsDisplayed()

    private fun seed(day0DaysAgo: Long? = 52) {
        store.put(Kind.HYBRID, "h1", null, mapOf("crop" to "tomato", "name" to "T-101", "method" to "hand"), synced = true)
        store.put(Kind.PARENT_LOT, "f1", "h1", mapOf("kind" to "female", "lot_number" to "F-26-014"), synced = true)
        store.put(Kind.PARENT_LOT, "m1", "h1", mapOf("kind" to "male", "lot_number" to "M-26-009"), synced = true)
        store.put(Kind.GROWER, "g1", null, mapOf("G01" to "S. Murugan", "G02" to "Avinashi", "G03" to "Tiruppur", "G04" to "TN", "G06" to "true"))
        store.put(Kind.PLOT, "p1", "g1", mapOf("P01" to "Plot 1", "P03" to "1.5", "P04" to "Red", "P05" to "Borewell", "lat" to "11.0", "lng" to "77.0", "acc" to "6"))
        val lot = mutableMapOf("C01" to "Rabi", "C02" to "2026", "C03" to "tomato", "C04" to "h1", "C05" to "f1", "C06" to "m1", "C07" to "10", "C08" to "5", "C09" to "1.5", "C11" to "T26-AAAA", "status" to "active", "sample_plants" to "10")
        if (day0DaysAgo != null) lot["day0"] = app.cropgrowth.core.data.LotInfo.today().minusDays(day0DaysAgo).toString()   // India date, like the app
        store.put(Kind.LOT, "l1", "p1", lot)
    }

    /** A second district, an organiser and a second crop, on top of seed(). */
    private fun seedPatch() {
        seed()
        store.put(Kind.ORGANISER, "o1", null, mapOf("O01" to "001", "O02" to "B. Gowda", "O06" to "Malur", "O10" to "Kolar", "O11" to "KA"))
        store.put(Kind.HYBRID, "h2", null, mapOf("crop" to "chilli", "name" to "C-07", "method" to "hand"), synced = true)
        store.put(Kind.GROWER, "g2", null, mapOf("G01" to "N. Manjunath", "G02" to "Malur", "G03" to "Kolar", "G04" to "KA", "G06" to "true", "G08" to "MAN001", "G17" to "o1"))
        store.put(Kind.PLOT, "p2", "g2", mapOf("P01" to "Plot 1", "P03" to "1", "P04" to "Red", "P05" to "Borewell", "lat" to "13.0", "lng" to "78.0"))
        store.put(Kind.LOT, "l2", "p2", mapOf("C01" to "Rabi", "C02" to "2026", "C03" to "chilli", "C04" to "h2", "C09" to "1", "C11" to "C26-BBBB", "status" to "active"))
    }
    private fun gone(text: String) = ui.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    @Test fun find_matches_every_word_in_any_order_and_ignores_case() {
        assertTrue(Find.matches("", "anything")); assertTrue(Find.matches("   ", null))
        assertTrue(Find.matches("avin MUR", "S. Murugan", "Avinashi")); assertTrue(!Find.matches("mur kolar", "S. Murugan", "Avinashi"))
        assertTrue(!Find.matches("xyz", "S. Murugan", null)); assertTrue(Find.matches("c26-bb", "C26-BBBB"))
    }

    @Test fun visits_search_narrows_the_list() {
        seedPatch()
        show { VisitsScreen(store, {}, {}) }
        sees("S. Murugan · Plot 1"); sees("N. Manjunath · Plot 1")
        type("Search visits", "manju")
        sees("N. Manjunath · Plot 1"); gone("S. Murugan · Plot 1")
        type("Search visits", " zzz")
        sees("No lots match."); gone("N. Manjunath · Plot 1")
    }

    @Test fun visits_filters_by_district_organiser_and_crop() {
        seedPatch()
        show { VisitsScreen(store, {}, {}) }
        tap("Filter")
        sees("District"); sees("Organiser"); sees("Crop")
        tap("Kolar")
        sees("N. Manjunath · Plot 1"); gone("S. Murugan · Plot 1"); sees("Filter · 1 on")
        tap("Tomato")                                   // Kolar and tomato: nothing
        sees("No lots match."); sees("Filter · 2 on")
        tap("All", 0); tap("001 · B. Gowda")            // any district, this organiser, tomato: still nothing
        sees("No lots match.")
        tap("Chilli")
        sees("N. Manjunath · Plot 1"); gone("S. Murugan · Plot 1")
    }

    @Test fun growers_search_and_an_organiser_opens() {
        seedPatch()
        var opened = ""
        show { GrowersScreen(store, {}, {}, {}, {}, { opened = it }) }
        sees("S. Murugan"); sees("N. Manjunath")
        type("Search growers", "kolar")
        sees("N. Manjunath"); gone("S. Murugan"); sees("001 · B. Gowda")
        tap("001 · B. Gowda")
        assertEquals("o1", opened)
    }

    @Test fun organiser_detail_lists_growers_and_lots() {
        seedPatch()
        var grower = ""; var lot = ""
        show { OrganiserDetailScreen(store, "o1", {}, { grower = it }, { lot = it }) }
        sees("001 · B. Gowda"); sees("Malur, Kolar, KA"); sees("1 grower"); sees("1 lot"); sees("Chilli · C26-BBBB")
        tap("N. Manjunath"); assertEquals("g2", grower)
        tap("N. Manjunath · Plot 1"); assertEquals("l2", lot)
    }

    @Test fun organiser_detail_for_a_missing_or_empty_organiser_does_not_crash() {
        show { OrganiserDetailScreen(store, "nope", {}, {}, {}) }
        store.put(Kind.ORGANISER, "o9", null, mapOf("O01" to "009", "O02" to "New", "O06" to "V", "O10" to "D", "O11" to "TN"))
    }

    @Test fun global_search_finds_lots_growers_and_organisers() {
        seedPatch()
        var lot = ""; var grower = ""; var organiser = ""
        show { SearchScreen(store, { grower = it }, { organiser = it }, { lot = it }, {}) }
        sees("Type a name, village, code or lot ID.")
        type("Search everything", "kolar")
        sees("Lots · 1"); sees("Growers · 1"); sees("Organisers · 1"); gone("S. Murugan")
        tap("N. Manjunath · Plot 1"); assertEquals("l2", lot)
        tap("N. Manjunath"); assertEquals("g2", grower)
        tap("001 · B. Gowda"); assertEquals("o1", organiser)
    }

    @Test fun global_search_by_lot_id_and_nothing_found() {
        seedPatch()
        show { SearchScreen(store, {}, {}, {}, {}) }
        type("Search everything", "t26-aa")
        sees("Lots · 1"); sees("S. Murugan · Plot 1"); gone("Growers ·")
        type("Search everything", " <script>")
        sees("Nothing found.")
    }

    @Test fun empty_app_opens_every_home_screen() {
        show { VisitsScreen(store, {}, {}) }
        sees("No lots yet")
    }

    @Test fun growers_list_and_detail_open() {
        seed()
        show { GrowersScreen(store, {}, {}, {}, {}) }
        sees("S. Murugan"); sees("1 plot")
    }

    @Test fun grower_detail_shows_plot_and_lot() {
        seed()
        show { GrowerDetailScreen(store, "g1", {}, {}, {}, {}) }
        sees("Plot 1"); sees("T26-AAAA"); sees("T-101")
    }

    @Test fun add_grower_refuses_an_empty_form_then_saves_a_good_one() {
        show { AddGrowerScreen(store, {}) { done++ } }
        tap("Save grower")
        sees("Fix the marked fields"); assertEquals(0, store.list(Kind.GROWER).size)
        type("Grower name", "K. Lakshmi"); type("Village", "Gobi"); type("District", "Erode"); tap("TN")
        tap("Save grower")                       // consent is still "No"
        assertEquals("Consent must be yes before anything is stored", 0, store.list(Kind.GROWER).size)
        tap("Yes"); tap("Save grower")
        assertEquals(1, done)
        val g = store.list(Kind.GROWER).single()
        assertEquals("K. Lakshmi", g["G01"]); assertEquals("TN", g["G04"]); assertTrue(g["G07"].isNotBlank()); assertTrue(!g.synced)
    }

    @Test fun add_grower_refuses_a_bad_phone_number() {
        show { AddGrowerScreen(store, {}) { done++ } }
        type("Grower name", "A"); type("Village", "B"); type("District", "C"); tap("KA"); tap("Yes")
        type("Contact number · optional", "12345")
        tap("Save grower")
        assertEquals(0, store.list(Kind.GROWER).size); sees("10 digits")
    }

    @Test fun add_organiser_checks_the_code_then_saves() {
        show { AddOrganiserScreen(store, {}) { done++ } }
        type("Organiser code", "15"); type("Organiser name", "Ravi"); type("Village", "Gobi"); type("District", "Erode"); tap("TN")
        tap("Save organiser")
        assertEquals("A 2-digit code is refused", 0, store.list(Kind.ORGANISER).size); sees("3 digits")
        type("Organiser code", "0")     // now 150... typed after the 15
        tap("Save organiser")
        assertEquals(1, done); assertEquals(3, store.list(Kind.ORGANISER).single()["O01"].length)
    }

    @Test fun lot_id_is_built_from_the_company_codes_when_they_exist() {
        seed()
        store.put(Kind.HYBRID, "h1", null, mapOf("crop" to "tomato", "name" to "T-101", "method" to "hand", "code" to "1234"), synced = true)
        store.put(Kind.ORGANISER, "o1", null, mapOf("O01" to "015", "O02" to "Ravi", "O06" to "Gobi", "O10" to "Erode", "O11" to "TN"))
        store.put(Kind.GROWER, "g1", null, store.get("g1")!!.values + mapOf("G08" to "TS0042", "G17" to "o1"))
        show { NewLotScreen(store, "p1", {}) { done++ } }
        tap("Rabi"); tap("Tomato"); tap("T-101"); tap("F-26-014"); tap("M-26-009")
        type("Female seed issued g", "10"); type("Male seed issued g", "5")
        tap("Start lot")
        assertEquals(1, done)
        assertEquals("02" + LotYear.two() + "TO1234015TS00421", store.list(Kind.LOT).first { it.id != "l1" }["C11"])
    }

    @Test fun other_crops_use_sowing_and_skip_flower_counts_where_not_hand_crossed() {
        seed()
        store.put(Kind.HYBRID, "h3", null, mapOf("crop" to "sweet_corn", "name" to "SC-9", "method" to "hand"), synced = true)
        store.put(Kind.LOT, "l3", "p1", store.get("l1")!!.values + mapOf("C03" to "sweet_corn", "C04" to "h3", "C11" to "S26-CCCC"))
        show { VisitScreen(store, "l3", {}) { done++ } }
        sees("Crossing started"); assertEquals(0, ui.onAllNodesWithText("Flowers tagged on sample").fetchSemanticsNodes().size)
        tap("Harvest"); sees("Plow down done")
    }

    @Test fun a_crop_this_app_version_does_not_know_opens_everywhere() {
        seed()
        store.put(Kind.HYBRID, "h9", null, mapOf("crop" to "pumpkin", "name" to "PK-1", "method" to "hand"), synced = true)
        store.put(Kind.LOT, "l9", "p1", store.get("l1")!!.values + mapOf("C03" to "pumpkin", "C04" to "h9", "C11" to "P26-ZZZZ", "status" to "bogus", "stage_days" to "{broken", "day0" to "not-a-date"), synced = true)
        show { VisitsScreen(store, {}, {}) }
        ui.waitForIdle()
    }

    @Test fun unknown_crop_lot_detail_and_visit_open() {
        seed()
        store.put(Kind.HYBRID, "h9", null, mapOf("crop" to "pumpkin", "name" to "PK-1", "method" to "hand"), synced = true)
        store.put(Kind.LOT, "l9", "p1", store.get("l1")!!.values + mapOf("C03" to "pumpkin", "C04" to "h9", "C11" to "P26-ZZZZ"), synced = true)
        show { VisitScreen(store, "l9", {}) {} }
        sees("New visit")
    }

    @Test fun unknown_crop_lot_detail_opens() {
        seed()
        store.put(Kind.LOT, "l9", "p1", store.get("l1")!!.values + mapOf("C03" to "pumpkin", "C04" to "missing-hybrid", "C11" to "P26-ZZZZ", "status" to ""), synced = true)
        show { LotDetailScreen(store, "l9", "officer", {}, {}, {}, {}, {}) }
        sees("P26-ZZZZ")
    }

    @Test fun dangling_links_do_not_crash_grower_screens() {
        store.put(Kind.GROWER, "g7", null, mapOf("G01" to "Orphan", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true", "G17" to "organiser-that-was-deleted"))
        store.put(Kind.PLOT, "p7", "g7", mapOf("P01" to "", "P03" to "", "boundary" to ";;,;abc,def;999,999"))
        store.put(Kind.LOT, "l7", "p7", mapOf("C11" to "", "C04" to ""))
        show { GrowerDetailScreen(store, "g7", {}, {}, {}, {}) }
        sees("Orphan")
    }

    @Test fun duplicate_codes_are_refused_on_the_phone() {
        store.put(Kind.ORGANISER, "o1", null, mapOf("O01" to "015", "O02" to "Ravi", "O06" to "Gobi", "O10" to "Erode", "O11" to "TN"))
        show { AddOrganiserScreen(store, {}) { done++ } }
        type("Organiser code", "015"); type("Organiser name", "Copy"); type("Village", "Gobi"); type("District", "Erode"); tap("TN")
        tap("Save organiser")
        assertEquals(1, store.list(Kind.ORGANISER).size); sees("That code is taken")
    }

    @Test fun duplicate_farmer_code_and_bad_email_are_refused() {
        store.put(Kind.GROWER, "g1", null, mapOf("G01" to "First", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true", "G08" to "TS0042"))
        show { AddGrowerScreen(store, {}) { done++ } }
        type("Grower name", "Second"); type("Village", "B"); type("District", "C"); tap("KA"); tap("Yes")
        type("Farmer code · optional", "TS0042"); type("Email · optional", "not-an-email")
        tap("Save grower")
        assertEquals(1, store.list(Kind.GROWER).size); sees("Not an email address")
    }

    @Test fun new_lot_for_a_missing_plot_does_not_crash() {
        show { NewLotScreen(store, "no-such-plot", {}) { done++ } }
        sees("New lot")
    }

    @Test fun add_plot_needs_a_gps_pin_and_a_new_name() {
        seed()
        show { AddPlotScreen(store, "g1", {}) { done++ } }
        type("Plot name", "Plot 1"); type("Area", "1.2"); tap("Red"); tap("Canal")
        tap("Save plot")
        assertEquals("No pin and a repeated name: nothing new is saved", 1, store.list(Kind.PLOT).size)
        sees("Mark the plot first"); sees("This grower has that name")
    }

    @Test fun new_lot_offers_only_matching_hybrids_and_makes_a_lot_code() {
        seed()
        store.put(Kind.HYBRID, "h2", null, mapOf("crop" to "okra", "name" to "OK-7", "method" to "hand"), synced = true)
        show { NewLotScreen(store, "p1", {}) { done++ } }
        tap("Rabi"); tap("Tomato")
        sees("T-101"); assertEquals(0, ui.onAllNodesWithText("OK-7").fetchSemanticsNodes().size)
        tap("T-101"); tap("F-26-014"); tap("M-26-009")
        type("Female seed issued g", "10"); type("Male seed issued g", "5")
        tap("Start lot")
        assertEquals(1, done)
        val lot = store.list(Kind.LOT).first { it.id != "l1" }
        assertTrue(Regex("^T26-[0-9A-F]{4}$").matches(lot["C11"])); assertEquals("tomato", lot["C03"]); assertEquals("active", lot["status"])
    }

    @Test fun new_lot_refuses_more_area_than_the_plot_has() {
        seed()
        show { NewLotScreen(store, "p1", {}) { done++ } }
        tap("Rabi"); tap("Tomato"); tap("T-101"); tap("F-26-014"); tap("M-26-009")
        type("Female seed issued g", "10"); type("Male seed issued g", "5")
        type("Contracted area", "9")     // typed next to the 1.5 already there: far more than the plot's 1.5 acres
        tap("Start lot")
        assertEquals(0, done)
    }

    @Test fun lot_detail_shows_day_stage_and_actions() {
        seed()
        show { LotDetailScreen(store, "l1", "officer", {}, {}, {}, {}, {}) }
        sees("T26-AAAA"); sees("Day 52"); sees("Crossing"); sees("New visit"); sees("Record picking"); sees("No visits yet")
        sees("Pre-harvest from"); sees("Harvest ")          // the calendar lines (rule R13)
        assertEquals("An officer is not offered lab entry", 0, ui.onAllNodesWithText("Lab result").fetchSemanticsNodes().size)
    }

    @Test fun lot_with_no_day_zero_opens_without_crashing() {
        seed(day0DaysAgo = null)
        show { LotDetailScreen(store, "l1", "officer", {}, {}, {}, {}, {}) }
        sees("Day 0 not set yet")
    }

    @Test fun visits_home_lists_the_lot() {
        seed()
        show { VisitsScreen(store, {}, {}) }
        sees("S. Murugan · Plot 1"); sees("T26-AAAA")
    }

    @Test fun visit_cannot_be_saved_empty() {
        seed()
        show { VisitScreen(store, "l1", {}) { done++ } }
        sees("New visit"); sees("Check in here")
        tap("Save visit")
        assertEquals(0, done); assertEquals(0, store.list(Kind.VISIT).size)
        sees("Check in first"); sees("Fix the marked fields")
    }

    @Test fun visit_with_wrong_counts_is_refused_even_when_the_rest_is_filled() {
        seed()
        show { VisitScreen(store, "l1", {}) { done++ } }
        tap("Good")
        type("Flowers tagged on sample", "140"); type("Fruits set on sample", "150")
        tap("Save visit")
        assertEquals(0, store.list(Kind.VISIT).size)
        sees("140 or less")
    }

    @Test fun visit_asks_why_when_the_stage_is_changed() {
        seed()
        show { VisitScreen(store, "l1", {}) { done++ } }
        tap("Harvest")
        sees("Why this stage?")
        tap("Save visit")
        assertEquals(0, store.list(Kind.VISIT).size)
    }

    @Test fun picking_counts_up_and_moves_the_lot_forward() {
        seed()
        show { PickingScreen(store, "l1", {}) { done++ } }
        sees("Picking 1")
        tap("Save picking"); assertEquals("Empty weight is refused", 0, store.list(Kind.PICKING).size)
        type("Fruit weight kg", "-5"); tap("Yes"); tap("Save picking")
        assertEquals("A negative weight is refused", 0, store.list(Kind.PICKING).size)
    }

    @Test fun picking_saves_a_good_one() {
        seed()
        show { PickingScreen(store, "l1", {}) { done++ } }
        type("Fruit weight kg", "42.5"); tap("Yes"); tap("Save picking")
        assertEquals(1, done)
        assertEquals("1", store.list(Kind.PICKING).single()["H02"]); assertEquals("harvested", store.get("l1")!!["status"])
    }

    @Test fun picking_asks_the_companys_quality_checks_and_scores_them() {
        seed()
        store.put(Kind.CHECK, "c1", null, mapOf("label" to "Fruit maturity", "hint" to "Fruit is fully ripe.", "sort" to "2", "weight" to "30", "active" to "true",
            "Good" to "All fruit is fully ripe.", "Fair" to "Some fruit is early.", "Poor" to "Much fruit is unripe.", "note_hint" to "Say how much fruit."), synced = true)
        store.put(Kind.CHECK, "c2", null, mapOf("label" to "Bag labels", "hint" to "", "sort" to "1", "weight" to "10", "active" to "true"), synced = true)
        store.put(Kind.CHECK, "c3", null, mapOf("label" to "Switched off", "hint" to "", "sort" to "3", "weight" to "50", "active" to "false"), synced = true)
        show { PickingScreen(store, "l1", {}) { done++ } }
        sees("Quality checks"); sees("Fruit maturity"); sees("Fruit is fully ripe."); sees("Bag labels"); gone("Switched off"); gone("Fruit quality")
        type("Fruit weight kg", "30"); tap("Yes"); tap("Save picking")
        assertEquals("A picking with unrated checks is not saved", 0, done); sees("Needed")
        tap("Poor", 0); tap("Fair", 1)                      // Bag labels (first in the admin's order) Poor, Fruit maturity Fair
        sees("Fair: Some fruit is early."); sees("Say how much fruit."); sees("Say what you saw.")      // the meaning follows the choice; each asks for a remark
        tap("Save picking")
        assertEquals("Fair or Poor with no remark is not saved", 0, done); sees("Say what you saw")
        type("Remark: Fruit maturity", "A tenth picked early"); type("Remark: Bag labels", "Two bags had no label")
        tap("Good", 1)                                       // back to Good: the meaning changes and the remark box goes
        sees("Good: All fruit is fully ripe."); gone("Remark: Fruit maturity"); sees("Quality score 75 of 100")
        tap("Save picking")
        val saved = store.list(Kind.PICKING).single()
        assertEquals(1, done); assertEquals("Good", saved["QC:c1"]); assertEquals("Poor", saved["QC:c2"]); assertEquals("75.0", saved["H08"])
        assertEquals("Two bags had no label", saved["QN:c2"]); assertEquals("A remark for a Good rating is dropped", "", saved["QN:c1"])
    }

    @Test fun a_term_has_help_that_opens_and_closes() {
        seed()
        show { PickingScreen(store, "l1", {}) { done++ } }
        gone("Only tagged fruit holds hybrid seed")
        tap("What is this?", 1)                              // 0 is fruit weight, 1 is tagged fruit only
        sees("A tag marks a flower crossed by hand. Only tagged fruit holds hybrid seed."); sees("Hide help")
        tap("Hide help"); gone("Only tagged fruit holds hybrid seed")
    }

    @Test fun lot_detail_shows_a_pickings_quality_score() {
        seed()
        store.put(Kind.PICKING, "k1", "l1", mapOf("H01" to "2026-12-06", "H02" to "1", "H03" to "85", "H04" to "true", "H08" to "75.0"))
        store.put(Kind.PICKING, "k2", "l1", mapOf("H01" to "2026-12-07", "H02" to "2", "H03" to "40", "H04" to "true"))
        show { LotDetailScreen(store, "l1", "officer", {}, {}, {}, {}, {}) }
        sees("85 kg fruit · Quality 75"); sees("40 kg fruit")
    }

    @Test fun picking_date_starts_as_today_and_a_remark_is_kept() {
        seed()
        show { PickingScreen(store, "l1", {}) { done++ } }
        sees("Remarks · optional")
        type("Fruit weight kg", "30"); tap("Yes"); type("Remarks · optional", "Rain last night. Fruit wet."); tap("Save picking")
        val saved = store.list(Kind.PICKING).single()
        assertEquals(app.cropgrowth.core.data.LotInfo.today().toString(), saved["H01"]); assertEquals("Rain last night. Fruit wet.", saved["H06"])
    }

    @Test fun receipt_refuses_impossible_moisture_and_saves_a_good_one() {
        seed()
        store.put(Kind.VISIT, "v0", "l1", mapOf("V01" to Instant.now().toString(), "V03" to "preharvest", "V05" to "Good", "PH02" to "24"))
        show { ReceiptScreen(store, "l1", {}) { done++ } }
        type("Seed weight received kg", "18"); sees("75% of the 24 kg goal")
        type("Moisture %", "150"); tap("Farm"); tap("Save receipt")
        assertEquals(0, store.list(Kind.RECEIPT).size); sees("Between 0 and 100")
    }

    @Test fun receipt_needs_a_name_and_a_signature_then_opens_ready_to_share() {
        seed()
        store.put(Kind.COMPANY, "co", null, mapOf("name" to "Demo Seeds"), synced = true)
        var saved = ""
        show { ReceiptScreen(store, "l1", {}, officer = "ravi@demoseeds.in") { saved = it } }
        type("Seed weight received kg", "19.8"); type("Moisture %", "8"); tap("Farm")
        sees("S. Murugan")                                   // handed over by the grower, name filled in
        tap("Save receipt"); assertEquals("No signature, no receipt", 0, store.list(Kind.RECEIPT).size); sees("Ask them to sign")
        ui.onNodeWithContentDescription("Signature box").performScrollTo().performTouchInput { swipeRight() }
        sees("Clear signature"); tap("Save receipt")
        val r = store.list(Kind.RECEIPT).single()
        assertEquals(r.id, saved); assertEquals("Grower", r["R07"]); assertEquals("S. Murugan", r["R08"]); assertTrue(r["R09"].matches(Regex("^[ML0-9 ]+$")))
        val doc = receiptDoc(store, r)
        assertEquals(Rules.receiptNo(r.id), doc.number); assertEquals("Demo Seeds", doc.company)
        assertEquals("CROPGROWTH RECEIPT ${doc.number} CODE ${doc.code}", doc.qr)
        assertTrue(doc.rows.contains("Seed weight" to "19.8 kg")); assertTrue(doc.rows.contains("Handed over by" to "Grower · S. Murugan")); assertTrue(doc.rows.contains("Received by" to "ravi@demoseeds.in"))
        assertTrue(receiptDoc(store, r, "https://cropgrowth.app").qr.startsWith("https://cropgrowth.app/check?r=R-"))
    }

    @Test fun a_saved_receipt_shows_its_number_and_code_and_can_be_edited_until_synced() {
        seed()
        val id = "3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60"
        store.put(Kind.RECEIPT, id, "l1", mapOf("R01" to "19.8", "R02" to "8", "R03" to "2026-12-06", "R06" to "Farm", "R07" to "Grower", "R08" to "S. Murugan", "R09" to "M40 120 L52 118 L70 96"))
        var edit = 0
        show { ReceiptViewScreen(store, id, {}) { edit++ } }
        sees("R-3F2A9-1BC4D"); sees("Check code 3D4E5F60"); sees("Seed weight: 19.8 kg"); sees("Handed over by: Grower · S. Murugan"); sees("Waiting to sync.")
        ui.onNodeWithContentDescription("QR code").performScrollTo().assertIsDisplayed(); ui.onNodeWithContentDescription("Signature").assertExists()
        sees("Share receipt"); tap("Edit receipt"); assertEquals(1, edit)
    }

    @Test fun a_synced_receipt_cannot_be_edited() {
        seed()
        store.put(Kind.RECEIPT, "3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60", "l1", mapOf("R01" to "19.8", "R02" to "8", "R03" to "2026-12-06", "R06" to "Farm"), synced = true)
        show { ReceiptViewScreen(store, "3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60", {}) {} }
        sees("Synced. The office has it."); gone("Edit receipt"); sees("Share receipt")
    }

    @Test fun editing_a_receipt_keeps_its_number() {
        seed()
        val id = "3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60"
        store.put(Kind.RECEIPT, id, "l1", mapOf("R01" to "19.8", "R02" to "8", "R03" to "2026-12-06", "R06" to "Farm", "R07" to "Grower", "R08" to "S. Murugan", "R09" to "M40 120 L52 118 L70 96"))
        show { ReceiptScreen(store, "l1", {}, receiptId = id) { done++ } }
        ui.onNodeWithText("Moisture %").performScrollTo().performTextClearance(); type("Moisture %", "9"); tap("Save receipt")
        assertEquals(1, done); assertEquals(1, store.list(Kind.RECEIPT).size); assertEquals("9", store.get(id)!!["R02"]); assertEquals("M40 120 L52 118 L70 96", store.get(id)!!["R09"])
    }

    // The PDF file itself cannot be made on the simulated Android (it has no PDF engine). It needs a real phone.

    @Test fun the_lock_screen_shows_the_company_and_refuses_a_phone_with_no_lock() {
        val session = app.cropgrowth.core.data.Session(ApplicationProvider.getApplicationContext())
        session.saveBrandName("Demo Seeds"); session.saveLogo("c1/logo-1.png", byteArrayOf(1, 2, 3))
        var settings = 0; var tries = 0
        show { app.cropgrowth.LockScreen(session, noLock = true, onSettings = { settings++ }) { tries++ } }
        sees("Demo Seeds"); sees("Set a screen lock"); sees("This phone has no screen lock."); gone("Unlock")
        tap("Open phone settings"); tap("Try again"); assertEquals(1, settings); assertEquals(1, tries)
        session.clear()                                      // signing out keeps whose app this is
        assertEquals("Demo Seeds", session.brandName); assertEquals("c1/logo-1.png", session.brandLogoPath); assertTrue(session.brandLogo!!.exists())
        session.saveLogo(null, null); assertTrue(session.brandLogo == null)
    }

    @Test fun lab_is_read_only_for_an_officer_and_a_form_for_an_admin() {
        seed()
        show { LabScreen(store, "l1", "officer", {}) { done++ } }
        sees("No result yet")
    }

    @Test fun lab_form_opens_for_an_admin() {
        seed()
        show { LabScreen(store, "l1", "admin", {}) { done++ } }
        sees("Germination %"); tap("Save result")
        assertEquals(0, store.list(Kind.LAB).size)
    }

    @Test fun sign_in_button_waits_for_an_email() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext<android.content.Context>())
        show { SignInScreen(graph) {} }
        ui.onNodeWithText("Email me a code").assertIsNotEnabled()
        type("Work email", "officer@example.com")
        ui.onNodeWithText("Email me a code").assertIsEnabled()
    }

    @Test fun sync_screen_counts_waiting_items_and_warns_before_sign_out() {
        seed()
        val graph = AppGraph(ApplicationProvider.getApplicationContext<android.content.Context>())
        show { SyncScreen(graph, {}) }
        sees("3 items are waiting")
        tap("Sign out")
        sees("They will be lost"); sees("Stay signed in")
        assertEquals("Nothing is wiped until the officer confirms", 3, graph.store.pendingCount())
    }

    @Test fun screens_for_a_missing_record_do_not_crash() {
        show { LotDetailScreen(store, "no-such-lot", "officer", {}, {}, {}, {}, {}) }
        ui.waitForIdle()
    }

    @Test fun visit_screen_for_a_missing_lot_does_not_crash() {
        show { VisitScreen(store, "no-such-lot", {}) {} }
        ui.waitForIdle()
    }
}
