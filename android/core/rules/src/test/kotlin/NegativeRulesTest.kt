import app.cropgrowth.core.rules.Rules
import app.cropgrowth.templates.Fields
import app.cropgrowth.templates.Templates
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bad, hostile and edge-case input. Nothing here may crash, and nothing invalid may pass. */
class NegativeRulesTest {
    private val crossing = Fields.group("crossing", "tomato")
    private val ok = mapOf("X01" to "true", "X02" to "2026-11-10", "X03" to "true", "X04" to "10", "X05" to "140", "X06" to "62")
    private fun bad(field: String, value: String) = field in Rules.validate(crossing, ok + (field to value))

    @Test fun numbers_that_are_not_numbers_are_rejected() {
        for (v in listOf("NaN", "Infinity", "-Infinity", "1e999", "abc", "12abc", "0x10", "١٢", "1,000", "--5", "'; drop table visits;--"))
            assertTrue(bad("X05", v), "X05 accepted '$v'")
    }

    @Test fun out_of_range_numbers_are_rejected() {
        assertTrue(bad("X05", "-1"))                        // >=0
        assertTrue(bad("X06", "141"))                       // <=X05
        assertTrue(bad("X05", "99999999999999999999"))      // absurdly large
        assertTrue(bad("X04", "2.5"))                       // int field
        val receipt = Fields.group("receipt", "tomato")
        val r = mapOf("R01" to "18", "R02" to "8", "R03" to "2026-12-01", "R06" to "Farm", "R07" to "Grower", "R08" to "S. Murugan", "R09" to "M40 120 L52 118")
        assertTrue("R09" in Rules.validate(receipt, r - "R09")); assertTrue("R08" in Rules.validate(receipt, r - "R08"))   // who handed over, and their signature
        assertTrue(Rules.validate(receipt, r).isEmpty())
        assertTrue("R02" in Rules.validate(receipt, r + ("R02" to "101")))
        assertTrue("R02" in Rules.validate(receipt, r + ("R02" to "-0.1")))
        assertTrue("R01" in Rules.validate(receipt, r + ("R01" to "0")))
        assertTrue("R01" in Rules.validate(receipt, r + ("R01" to "-3")))
    }

    @Test fun bad_dates_are_rejected() {
        for (v in listOf("2026-02-30", "2026-13-01", "01/12/2026", "tomorrow", "2026-11-1", "0000-00-00"))
            assertTrue(bad("X02", v), "X02 accepted '$v'")
        assertTrue(bad("X11", "2026-11-10"))                // must be after X02, not equal
        assertTrue(bad("X11", "2026-11-09"))
        assertFalse(bad("X11", "2026-11-11"))
    }

    @Test fun text_limits() {
        val grower = Fields.group("grower")
        val g = mapOf("G01" to "A", "G02" to "B", "G03" to "C", "G04" to "TN", "G06" to "true")
        assertTrue(Rules.validate(grower, g).isEmpty())
        assertTrue("G01" in Rules.validate(grower, g + ("G01" to "   ")))             // spaces only is empty
        assertTrue("G01" in Rules.validate(grower, g + ("G01" to "x".repeat(5000))))  // absurdly long
        assertTrue("G04" in Rules.validate(grower, g + ("G04" to "ZZ")))              // not one of the listed states
        for (v in listOf("123456789", "12345678901", "98765-4321", "+919876543210", "abcdefghij"))
            assertTrue("G05" in Rules.validate(grower, g + ("G05" to v)), "G05 accepted '$v'")
        assertTrue("G06" in Rules.validate(grower, g + ("G06" to "yes")))             // only the word true counts
        // Markup and control characters are plain text: stored as typed, never run.
        assertTrue(Rules.validate(grower, g + ("G01" to "<script>alert(1)</script>")).isEmpty())
    }

    @Test fun codes_and_email() {
        val org = Fields.group("organiser")
        val o = mapOf("O01" to "015", "O02" to "Ravi", "O06" to "Gobi", "O10" to "Erode", "O11" to "TN")
        assertTrue(Rules.validate(org, o).isEmpty())
        for (v in listOf("15", "0150", "01a", "o15", " 15")) assertTrue("O01" in Rules.validate(org, o + ("O01" to v)), "O01 accepted '$v'")
        for (v in listOf("5600", "56000a", "5600011")) assertTrue("O12" in Rules.validate(org, o + ("O12" to v)), "O12 accepted '$v'")
        for (v in listOf("a@b", "a b@c.d", "@b.co", "plain")) assertTrue("O14" in Rules.validate(org, o + ("O14" to v)), "O14 accepted '$v'")
        assertTrue(Rules.validate(org, o + mapOf("O12" to "638452", "O13" to "9876543210", "O14" to "ravi@example.com")).isEmpty())
        val grower = Fields.get("G08")
        for (v in listOf("ts0042", "TS-042", "TS00421", "TS004")) assertTrue("G08" in Rules.validate(grower, mapOf("G08" to v)), "G08 accepted '$v'")
        assertTrue(Rules.validate(grower, mapOf("G08" to "TS0042")).isEmpty())
    }

    @Test fun plow_down_fields_count_only_when_done() {
        val pd = Fields.group("plowdown")
        assertTrue(Rules.validate(pd, mapOf("PD01" to "false", "PD02" to "not a date")).isEmpty())   // ignored unless done
        assertTrue("PD02" in Rules.validate(pd, mapOf("PD01" to "true", "PD02" to "not a date")))
    }

    @Test fun lot_id_refuses_bad_codes() {
        val ok = { h: String, o: String, f: String, n: Int -> Rules.lotId("01", "2026", "HP", h, o, f, n) }
        assertEquals("0126HP1234015TS00421", ok("1234", "015", "TS0042", 1))
        for ((h, o, f) in listOf(Triple("12a4", "015", "TS0042"), Triple("1234", "o15", "TS0042"), Triple("1234", "015", "ts0042"), Triple("1234", "015", "TS 042"),
            Triple("१२३४", "015", "TS0042"), Triple("12345", "015", "TS0042"), Triple("1234", "015", "TS0042X"), Triple("", "", "")))
            assertNull(ok(h, o, f, 1), "accepted $h/$o/$f")
        assertNull(ok("1234", "015", "TS0042", 0)); assertNull(ok("1234", "015", "TS0042", 100)); assertNull(ok("1234", "015", "TS0042", -1))
        assertNull(Rules.lotId("01", "26", "HP", "1234", "015", "TS0042", 1))          // year must be 4 digits
        assertEquals("-", Rules.shortLotId("", "", ""))                               // never crashes on empty input
    }

    @Test fun unknown_crop_never_crashes() {
        assertEquals("nursery", Templates.firstStage("pumpkin"))
        assertTrue(Templates.stageOrder("pumpkin").size == 5)
        assertEquals("pumpkin", Templates.cropKey("Pumpkin")); assertEquals("bitter_gourd", Templates.cropKey("bitter GOURD"))
        assertTrue(Templates.template("pumpkin").stages.isNotEmpty())                    // a safe default, not an exception
        assertTrue(Fields.group("crossing", "pumpkin").none { it.id == "X05" })          // crop-specific fields stay hidden
    }

    @Test fun ratios() {
        val nursery = Fields.get("N05")
        for (v in listOf("4", "4:", ":1", "0:1", "4:0", "a:b", "4:1:1", "-4:1")) assertTrue("N05" in Rules.validate(nursery, mapOf("N05" to v)), "N05 accepted '$v'")
        assertTrue(Rules.validate(nursery, mapOf("N05" to "4:1")).isEmpty())
        assertTrue(Rules.validate(nursery, mapOf("N05" to "4 : 1")).isEmpty())
    }

    @Test fun maths_never_gives_nonsense() {
        assertNull(Rules.fruitSetPct(-5, 3))
        assertNull(Rules.fruitSetPct(10, -3))
        assertNull(Rules.fruitSetPct(0, 5))
        assertNull(Rules.yieldPct(18.0, 0.0))
        assertNull(Rules.yieldPct(18.0, -4.0))
        assertNull(Rules.yieldPct(-18.0, 24.0))
        assertNull(Rules.yieldPct(Double.NaN, 24.0))
        assertFalse(Rules.onSite(Double.NaN))
        assertFalse(Rules.onSite(Rules.distanceM(Double.NaN, 77.0, 11.0, 77.0)))
        assertEquals(0, Rules.daysLate(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 8)))
    }

    @Test fun stages_survive_bad_settings() {
        val tomato = Templates.crops.getValue("tomato").stages
        assertEquals("nursery", Rules.suggestedStage(-400, tomato, "nursery"))
        assertEquals("harvest", Rules.suggestedStage(Int.MAX_VALUE, tomato, "nursery"))
        assertEquals("nursery", Rules.suggestedStage(50, emptyMap(), "nursery"))                              // no ranges at all
        assertEquals("x", Rules.suggestedStage(50, mapOf("crossing" to 70..30, "x" to 0..0), "nursery"))    // reversed range is ignored, no crash
        assertEquals("nursery", Rules.suggestedStage(50, mapOf("crossing" to 70..30), "nursery"))
        assertEquals(-51, Rules.daysAfterStart(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 10, 11)))       // visit before day 0
    }

    @Test fun status_and_edit_rules_hold() {
        assertEquals("tested", Rules.nextStatus("tested", "picking"))
        assertEquals("active", Rules.nextStatus("active", "nonsense"))
        assertEquals("bogus", Rules.nextStatus("bogus", "picking"))       // an unknown status is left alone
        assertFalse(Rules.canEditVisit(isAuthor = false, synced = false))
        assertFalse(Rules.canEditVisit(isAuthor = false, synced = true))
    }

    @Test fun unknown_and_extra_keys_do_not_break_the_check() {
        val extra = ok + mapOf("ZZ99" to "x", "" to "y", "X05 " to "9")
        assertTrue(Rules.validate(crossing, extra).isEmpty())
        assertTrue(Rules.validate(emptyList(), extra).isEmpty())
    }
}
