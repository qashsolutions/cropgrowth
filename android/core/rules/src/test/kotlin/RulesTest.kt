import app.cropgrowth.core.rules.Rules
import app.cropgrowth.templates.Fields
import app.cropgrowth.templates.Templates
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The worked examples in spec/rules.md. The server tests use the same ones. */
class RulesTest {
    private val tomato = Templates.crops.getValue("tomato")

    @Test fun r1_days_after_start() = assertEquals(52, Rules.daysAfterStart(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 12, 1)))

    @Test fun r2_suggested_stage() {
        assertEquals("crossing", Rules.suggestedStage(52, tomato.stages, "nursery"))
        assertEquals("vegetative", Rules.suggestedStage(0, tomato.stages, "nursery"))
        assertEquals("nursery", Rules.suggestedStage(null, tomato.stages, "nursery"))
        assertEquals("harvest", Rules.suggestedStage(400, tomato.stages, "nursery"))
    }

    @Test fun r3_override_needs_reason() {
        assertTrue(Rules.overrideNeedsReason("harvest", "crossing"))
        assertFalse(Rules.overrideNeedsReason("crossing", "crossing"))
    }

    @Test fun r4_next_visit() {
        val due = Rules.nextVisitDue(LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 8), due)
        assertFalse(Rules.overdue(LocalDate.of(2026, 12, 8), due))
        assertTrue(Rules.overdue(LocalDate.of(2026, 12, 9), due))
        assertEquals(1, Rules.daysLate(LocalDate.of(2026, 12, 9), due))
    }

    @Test fun r5_fruit_set() {
        assertEquals(44.3, Rules.fruitSetPct(140, 62))
        assertNull(Rules.fruitSetPct(0, 0))
    }

    @Test fun r6_yield() = assertEquals(75, Rules.yieldPct(18.0, 24.0))

    @Test fun r7_save_check() {
        val crossing = Fields.group("crossing", "tomato")
        val base = mapOf("X01" to "true", "X02" to "2026-11-10", "X03" to "true", "X04" to "10", "X05" to "140")
        assertTrue("X06" in Rules.validate(crossing, base + ("X06" to "150")))      // more fruit than flowers: rejected
        assertTrue(Rules.validate(crossing, base + ("X06" to "62")).isEmpty())
        assertTrue("X06" in Rules.validate(crossing, base))                         // mandatory and empty
        // X02 is only needed once crossing has started.
        assertFalse("X02" in Rules.validate(crossing, mapOf("X01" to "false")))
        val grower = Fields.group("grower")
        assertTrue("G06" in Rules.validate(grower, mapOf("G01" to "A", "G02" to "B", "G03" to "C", "G04" to "TN", "G06" to "false")))
        assertTrue("G05" in Rules.validate(grower, mapOf("G05" to "12345")))
        // Contracted area cannot be more than the plot area.
        assertTrue("C09" in Rules.validate(Fields.get("C09"), mapOf("C09" to "2"), mapOf("P03" to "1.5")))
    }

    @Test fun r8_on_site() {
        val d = Rules.distanceM(11.0, 77.0, 11.0003, 77.0)   // about 33 m north
        assertTrue(d > 30 && d < 36)
        assertTrue(Rules.onSite(d, Templates.gpsToleranceM))
        assertFalse(Rules.onSite(Rules.distanceM(11.0, 77.0, 11.001, 77.0), 50))
    }

    @Test fun r9_lot_status() {
        assertEquals("harvested", Rules.nextStatus("active", "picking"))
        assertEquals("received", Rules.nextStatus("harvested", "receipt"))
        assertEquals("received", Rules.nextStatus("received", "picking"))   // never moves back
        assertEquals("tested", Rules.nextStatus("received", "lab"))
    }

    @Test fun r11_lot_id_from_codes() {
        assertEquals("0126HP1234015TS00421", Rules.lotId(Templates.SEASON_CODE["Kharif"], "2026", Templates.CROP_CODE["chilli"], "1234", "015", "TS0042", 1))
        assertNull(Rules.lotId("01", "2026", "HP", "", "015", "TS0042", 1))          // hybrid has no code
        assertNull(Rules.lotId("01", "2026", "HP", "1234", "15", "TS0042", 1))       // organiser code too short
        assertNull(Rules.lotId(null, "2026", "HP", "1234", "015", "TS0042", 1))      // unknown season
        assertEquals("T26-A1B2", Rules.shortLotId("tomato", "2026", "a1b2c3d4-0000"))
    }

    @Test fun stages_by_crop() {
        assertEquals("sowing", Templates.firstStage("okra")); assertEquals("sowing", Templates.firstStage("sweet_corn"))
        assertEquals("nursery", Templates.firstStage("tomato")); assertEquals("nursery", Templates.firstStage("onion"))
        assertEquals("plowdown", Templates.visitGroup("harvest"))
        // Sweet corn and onion are not hand-crossed: no flower and fruit counts for them.
        assertTrue(Fields.group("crossing", "sweet_corn").none { it.id == "X05" })
        assertTrue(Fields.group("crossing", "watermelon").any { it.id == "X05" })
        assertTrue(Fields.group("sowing", "cucumber").isNotEmpty()); assertTrue(Fields.group("nursery", "cucumber").isEmpty())
    }

    @Test fun r12_area_from_boundary() {
        val square = listOf(11.000 to 77.000, 11.000 to 77.001, 11.001 to 77.001, 11.001 to 77.000)
        assertEquals(12137.1, Rules.boundaryAreaM2(square))
        assertEquals(3.0, Rules.areaIn(12137.1, "acre"))
        assertEquals(12137.1, Rules.boundaryAreaM2(square.reversed()))          // walking the other way round gives the same area
        assertNull(Rules.boundaryAreaM2(square.take(2)))
        assertNull(Rules.boundaryAreaM2(listOf(11.0 to 77.0, Double.NaN to 77.0, 11.1 to 77.1)))
        assertEquals(0.0, Rules.boundaryAreaM2(listOf(11.0 to 77.0, 11.0 to 77.0, 11.0 to 77.0)))   // three taps on one spot
    }

    @Test fun r13_crop_calendar() {
        val day0 = LocalDate.of(2026, 10, 10)
        val starts = Rules.stageStarts(day0, tomato.stages)
        assertEquals(LocalDate.of(2026, 11, 9), starts["crossing"]); assertEquals(LocalDate.of(2026, 12, 20), starts["preharvest"])
        assertEquals(LocalDate.of(2027, 1, 3) to LocalDate.of(2027, 2, 7), Rules.harvestWindow(day0, tomato.stages))
        assertEquals(LocalDate.of(2026, 12, 28), Rules.harvestWindow(day0, tomato.stages, LocalDate.of(2026, 12, 28))!!.first)   // PH03 wins
        assertTrue(Rules.stageStarts(null, tomato.stages).isEmpty()); assertNull(Rules.harvestWindow(null, tomato.stages))
        assertNull(Rules.harvestWindow(day0, emptyMap()))
    }

    @Test fun r14_projected_yield() {
        assertEquals(19.2 to "history", Rules.projectedKg(null, null, 24.0, 0.80, 3))
        assertEquals(22.0 to "estimate", Rules.projectedKg(null, 22.0, 24.0, 0.80, 3))
        assertEquals(18.0 to "received", Rules.projectedKg(18.0, 22.0, 24.0, 0.80, 3))
        assertEquals(24.0 to "expected", Rules.projectedKg(null, null, 24.0, 0.80, 2))      // too little history to lean on
        assertEquals(24.0 to "expected", Rules.projectedKg(null, null, 24.0, null, 9))
        assertNull(Rules.projectedKg(null, null, null, 0.8, 9))
    }

    @Test fun r16_trial_plan_and_grace() {
        fun d(s: String) = LocalDate.parse(s)
        assertEquals(d("2027-01-15"), Rules.addBusinessDays(d("2027-01-01"), 10))      // a Friday: two weekends are skipped
        assertEquals(d("2027-01-13"), Rules.addBusinessDays(d("2026-12-30"), 10))
        assertEquals(d("2027-01-01"), Rules.addBusinessDays(d("2027-01-01"), 0))
        fun trial(day: String) = Rules.accessState(false, true, d("2026-12-30"), null, 10, d(day))
        assertEquals(listOf("trial", "grace", "grace", "trial_ended"), listOf("2026-12-30", "2026-12-31", "2027-01-13", "2027-01-14").map(::trial))
        fun paid(day: String) = Rules.accessState(false, true, d("2026-12-30"), d("2027-01-01"), 10, d(day))
        assertEquals(listOf("active", "grace", "grace", "plan_ended"), listOf("2027-01-01", "2027-01-02", "2027-01-15", "2027-01-16").map(::paid))
        assertEquals("active", Rules.accessState(false, false, d("2020-01-01"), null, 10, d("2030-01-01")))       // a plan that needs no subscription
        assertEquals("suspended", Rules.accessState(true, true, d("2026-12-30"), d("2027-01-01"), 10, d("2027-01-01")))
        assertEquals("active", Rules.accessState(false, true, null, null, 10, d("2030-01-01")))                   // nothing known yet: do not lock the officer out
        assertTrue(Rules.accessAllowed("grace")); assertFalse(Rules.accessAllowed("trial_ended")); assertFalse(Rules.accessAllowed("suspended"))
    }

    @Test fun r17_reminder_days() {
        fun d(s: String) = LocalDate.parse(s)
        val ended = d("2027-01-01")
        fun due(day: String) = Rules.reminderDue(Rules.accessState(false, true, d("2026-12-30"), ended, 10, d(day)), ended, d(day))
        assertEquals(listOf(false, true, false, true, true, false), listOf("2027-01-01", "2027-01-02", "2027-01-03", "2027-01-04", "2027-01-14", "2027-01-16").map(::due))
    }

    @Test fun every_help_text_belongs_to_a_real_field_and_is_short() {
        assertTrue(Fields.helpIds.size >= 60)
        for (id in Fields.helpIds) {
            assertTrue(Fields.byId(id) != null, "Help for $id has no field")
            val help = Fields.help(id)!!
            assertTrue(help.length <= 90, "Help for $id is too long: $help")
            for (sentence in help.split(". ")) assertTrue(sentence.trim().split(" ").size <= 8, "Help for $id has a long sentence: $sentence")
        }
        assertEquals("A tag marks a flower crossed by hand. Only tagged fruit holds hybrid seed.", Fields.help("H04")); assertNull(Fields.help("G01"))
    }

    @Test fun r19_receipt_number_and_check_code() {
        val id = "3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60"
        assertEquals("R-3F2A9-1BC4D", Rules.receiptNo(id)); assertEquals("3D4E5F60", Rules.receiptCode(id))
        assertEquals("CROPGROWTH RECEIPT R-3F2A9-1BC4D CODE 3D4E5F60", Rules.receiptQr("R-3F2A9-1BC4D", "3D4E5F60", ""))
        assertEquals("https://cropgrowth.app/check?r=R-3F2A9-1BC4D&c=3D4E5F60", Rules.receiptQr("R-3F2A9-1BC4D", "3D4E5F60", "https://cropgrowth.app/"))
        assertEquals("", Rules.receiptNo("short")); assertEquals("", Rules.receiptCode(""))
    }

    @Test fun r18_quality_score() {
        val weights = mapOf("maturity" to 30, "purity" to 30, "disease" to 20, "ripening" to 10, "soundness" to 10)
        assertEquals(75.0, Rules.qualityScore(weights, mapOf("maturity" to "Good", "purity" to "Fair", "disease" to "Good", "ripening" to "Poor", "soundness" to "Good")))
        assertEquals(100.0, Rules.qualityScore(weights, mapOf("maturity" to "Good", "purity" to "Good")))          // only rated checks count
        assertNull(Rules.qualityScore(weights, emptyMap())); assertNull(Rules.qualityScore(mapOf("a" to 0), mapOf("a" to "Good")))
        assertEquals(0.0, Rules.qualityScore(weights, mapOf("maturity" to "Poor")))
        assertEquals(50.0, Rules.qualityScore(weights, mapOf("maturity" to "Fair", "unknown" to "Good", "purity" to "Excellent")))   // junk is ignored
        assertEquals(66.7, Rules.qualityScore(mapOf("a" to 1, "b" to 1, "c" to 1), mapOf("a" to "Good", "b" to "Good", "c" to "Poor")))
    }

    @Test fun r15_seed_balance() {
        assertEquals(300.0, Rules.seedBalance(500.0, listOf(120.0, 80.0)))
        assertNull(Rules.seedBalance(null, listOf(120.0)))
        assertEquals(-20.0, Rules.seedBalance(100.0, listOf(120.0)))      // more issued than stock shows as a shortfall, not zero
    }

    @Test fun r10_edit_window() {
        assertTrue(Rules.canEditVisit(isAuthor = true, synced = false))
        assertFalse(Rules.canEditVisit(isAuthor = true, synced = true))
    }

    @Test fun spec_files_load() {
        assertEquals(152, Fields.all.size)
        assertEquals(11, Templates.crops.size)
        assertEquals(listOf("tomato", "chilli", "okra"), Templates.crops.keys.take(3))
        assertEquals(Templates.crops.keys, Templates.CROP_LABEL.keys)
        assertEquals(Templates.crops.keys, Templates.CROP_CODE.keys)
        // Every crop on the lot form's list maps back to a crop key that has a template.
        for (label in Fields.byId("C03")!!.options) assertTrue(Templates.cropKey(label) in Templates.crops, label)
        // Every crop's stages start at day 0 and leave no gap.
        for ((crop, t) in Templates.crops) {
            var next = 0
            for (range in t.stages.values) { assertEquals(next, range.first, crop); next = range.last + 1 }
        }
        assertEquals(7, Templates.visitIntervalDays)
    }
}
