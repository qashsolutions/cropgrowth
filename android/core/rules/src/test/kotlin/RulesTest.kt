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

    @Test fun r10_edit_window() {
        assertTrue(Rules.canEditVisit(isAuthor = true, synced = false))
        assertFalse(Rules.canEditVisit(isAuthor = true, synced = true))
    }

    @Test fun spec_files_load() {
        assertEquals(126, Fields.all.size)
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
