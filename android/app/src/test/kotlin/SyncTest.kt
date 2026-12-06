import androidx.test.core.app.ApplicationProvider
import app.cropgrowth.core.data.Api
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.PlainSync
import app.cropgrowth.core.data.Session
import app.cropgrowth.core.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The sync engine against a fake server: what it sends, and how it copes when the server misbehaves. */
@RunWith(RobolectricTestRunner::class)
class SyncTest {
    private lateinit var server: MockWebServer
    private lateinit var store: Store
    private lateinit var session: Session
    private lateinit var sync: PlainSync
    private val seen = ArrayList<Pair<String, String>>()            // "METHOD path" to body
    private var reply: (RecordedRequest) -> MockResponse? = { null }  // per-test override

    @Before fun start() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        store = Store(context); store.clear()
        session = Session(context)
        session.access = null
        session.accessToken = "token-1"; session.refreshToken = "refresh-1"; session.userId = "officer-1"; session.companyId = "company-1"; session.role = "officer"
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = if (request.path!!.startsWith("/storage/")) "(file)" else request.body.readUtf8()
                synchronized(seen) { seen += "${request.method} ${request.path!!.substringBefore('?')}" to body }
                reply(request)?.let { return it }
                return if (request.method == "GET") MockResponse().setBody("[]") else MockResponse().setResponseCode(201)
            }
        }
        server.start()
        sync = PlainSync(Api(server.url("/").toString().replace("localhost", "127.0.0.1"), "publishable", session, localTestServer = true), store, session)
    }
    @After fun stop() { runCatching { server.shutdown() }; store.close() }

    private fun plan(trialEnds: String, paidUntil: String?, full: Boolean = false) = MockResponse().setBody(
        """{"state":"x","suspended":false,"needs_subscription":true,"trial_ends_on":"$trialEnds","paid_until":${paidUntil?.let { "\"$it\"" } ?: "null"},"grace_days":10,"storage_full":$full,"plan_label":"Starter"}""")
    private fun saves() = synchronized(seen) { seen.count { (it.first.startsWith("POST /rest/v1/") && !it.first.contains("/rpc/")) || it.first.startsWith("POST /storage/") } }

    @Test fun nothing_is_sent_once_the_plan_has_ended_and_it_goes_when_paid() = runBlocking {
        seedVisit()
        val waiting = store.pendingCount()
        reply = { r -> if (r.path!!.startsWith("/rest/v1/rpc/my_access")) plan("2020-01-01", null) else null }
        assertEquals("Your trial has ended. Ask your office.", sync.sync().message)
        assertEquals("The work stays on the phone", waiting, store.pendingCount()); assertEquals(0, saves())
        reply = { r -> if (r.path!!.startsWith("/rest/v1/rpc/my_access")) plan("2020-01-01", "2020-06-01") else null }
        assertEquals("Your plan has ended. Ask your office.", sync.sync().message); assertEquals(0, saves())
        server.shutdown()                                   // no signal: the phone still knows the plan has ended
        assertEquals("Your plan has ended. Ask your office.", sync.sync().message)
    }

    @Test fun work_goes_in_the_grace_period_and_a_junk_plan_reply_locks_nobody_out() = runBlocking {
        seedVisit()
        val yesterday = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(1).toString()
        reply = { r -> if (r.path!!.startsWith("/rest/v1/rpc/my_access")) plan(yesterday, null) else null }
        sync.sync()
        assertTrue("Grace period: saves go through", saves() > 0); assertEquals(0, store.pendingCount())
        assertEquals("grace", session.access!!.state(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))))
        session.access = null
        store.put(Kind.GROWER, "g2", null, mapOf("G01" to "B", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true"))
        reply = { r -> if (r.path!!.startsWith("/rest/v1/rpc/my_access")) MockResponse().setBody("<html>Wi-Fi login</html>") else null }
        sync.sync()
        assertEquals(0, store.pendingCount()); assertEquals(null, session.access)
    }

    @Test fun the_company_and_parent_seed_come_from_the_two_officer_safe_functions_not_the_tables() = runBlocking {
        reply = { r -> when {
            r.path!!.startsWith("/rest/v1/rpc/my_brand") -> MockResponse().setBody("""[{"id":"co","name":"Demo Seeds","logo_path":null}]""")
            r.path!!.startsWith("/rest/v1/rpc/my_parent_lots") -> MockResponse().setBody("""[{"id":"pf1","hybrid_id":"h1","kind":"female","lot_number":"TH-F-2601"}]""")
            else -> null } }
        sync.sync()
        assertEquals("Demo Seeds", store.list(Kind.COMPANY).single()["name"])
        assertEquals("TH-F-2601", store.list(Kind.PARENT_LOT).single()["lot_number"])
        val asked = synchronized(seen) { seen.map { it.first } }
        assertTrue("The phone must not read the company table", asked.none { it.contains("/rest/v1/companies") })
        assertTrue("The phone must not read the parent seed table", asked.none { it.contains("/rest/v1/parent_lots") })
    }

    @Test fun quality_checks_come_down_and_a_pickings_ratings_go_up_as_one_object() = runBlocking {
        seedVisit()
        store.put(Kind.PICKING, "k1", "l1", mapOf("H01" to "2026-12-06", "H02" to "1", "H03" to "85", "H04" to "true", "H06" to "Rain last night", "QC:c1" to "Good", "QC:c2" to "Poor", "QN:c2" to "Two bags had no label", "QN:c1" to "", "H08" to "75.0"))
        reply = { r -> if (r.method == "GET" && r.path!!.startsWith("/rest/v1/quality_checks")) MockResponse().setBody(
            """[{"id":"c1","label":"Fruit maturity","hint":"Fruit is fully ripe.","sort":1,"weight":30,"active":true,"good_text":"All fruit is fully ripe.","fair_text":"Some early.","poor_text":"Much unripe.","note_hint":"Say how much."},{"id":"c2","label":"Bag labels","hint":null,"sort":2,"weight":10,"active":false}]""") else null }
        sync.sync()
        val checks = store.list(Kind.CHECK).sortedBy { it["sort"] }
        assertEquals(listOf("Fruit maturity", "Bag labels"), checks.map { it["label"] }); assertEquals("30", checks[0]["weight"]); assertEquals("false", checks[1]["active"]); assertEquals("Some early.", checks[0]["Fair"]); assertEquals("", checks[1]["Good"])
        val sent = body("/rest/v1/pickings")
        assertEquals("Good", text(sent["checks"]!!.jsonObject, "c1")); assertEquals("Poor", text(sent["checks"]!!.jsonObject, "c2")); assertEquals("Rain last night", text(sent, "remarks"))
        assertEquals("Two bags had no label", text(sent["check_notes"]!!.jsonObject, "c2")); assertTrue(sent["check_notes"]!!.jsonObject["c1"] == null)
        assertTrue("The score is the server's to work out", sent["quality_score"] == null)
    }

    private fun body(path: String): JsonObject = Json.parseToJsonElement(seen.first { it.first == "POST $path" }.second).jsonObject
    private fun text(o: JsonObject, key: String) = (o[key] as? JsonPrimitive)?.content

    private fun seedVisit(): String {
        store.put(Kind.GROWER, "g1", null, mapOf("G01" to "Murugan", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true"))
        store.put(Kind.PLOT, "p1", "g1", mapOf("P01" to "Plot 1", "P03" to "1.5", "P04" to "Red", "P05" to "Borewell", "lat" to "11.0", "lng" to "77.0", "acc" to "6"))
        store.put(Kind.LOT, "l1", "p1", mapOf("C01" to "Rabi", "C02" to "2026", "C03" to "tomato", "C04" to "h1", "C05" to "f1", "C06" to "m1", "C07" to "10", "C08" to "5", "C09" to "1.5", "C11" to "T26-AAAA", "status" to "active"))
        val photo = File.createTempFile("photo", ".jpg").apply { writeText("jpg") }
        store.put(Kind.VISIT, "v1", "l1", mapOf("V01" to "2026-12-01T05:00:00Z", "V03" to "crossing", "V05" to "Good", "V06" to photo.path, "V12" to photo.path,
            "lat" to "11.0001", "lng" to "77.0", "acc" to "5", "suggested" to "crossing", "on_site" to "true",
            "X01" to "true", "X04" to "10", "X05" to "140", "X06" to "62", "V11" to "All fine", "V04" to ""))
        return "v1"
    }

    @Test fun sends_everything_in_order_with_the_right_shape() = runBlocking {
        seedVisit()
        val report = sync.sync()
        assertEquals(0, report.failed); assertNull(report.message); assertEquals(4, report.sent)
        val posts = seen.filter { it.first.startsWith("POST") }.map { it.first.removePrefix("POST ") }
        // Parents go before children. Photos go before the visit row that points at them.
        assertTrue(posts.indexOf("/rest/v1/growers") < posts.indexOf("/rest/v1/plots"))
        assertTrue(posts.indexOf("/rest/v1/plots") < posts.indexOf("/rest/v1/lots"))
        assertTrue(posts.indexOf("/storage/v1/object/visit-selfies/company-1/v1/selfie.jpg") < posts.indexOf("/rest/v1/visits"))
        assertTrue(posts.indexOf("/rest/v1/visits") < posts.indexOf("/rest/v1/visit_photos"))

        val grower = body("/rest/v1/growers")
        assertEquals("company-1", text(grower, "company_id")); assertEquals("officer-1", text(grower, "created_by")); assertEquals("Murugan", text(grower, "name"))
        val visit = body("/rest/v1/visits")
        assertEquals("Field work names this phone", session.deviceId, text(visit, "device_id"))
        assertEquals("officer-1", text(visit, "officer_id")); assertEquals("good", text(visit, "crop_condition")); assertEquals("crossing", text(visit, "suggested_stage"))
        assertFalse("The phone must not claim on-site; the server decides", visit.containsKey("on_site"))
        assertFalse(visit.containsKey("override_reason"))
        val data = visit["data"]!!.jsonObject
        assertEquals(setOf("X01", "X04", "X05", "X06", "V11"), data.keys)                      // field ids only: no lat, suggested, on_site
        assertEquals("140", data["X05"].toString()); assertEquals("true", data["X01"].toString())  // real numbers and booleans, not text
        assertEquals(0, store.pendingCount())
    }

    @Test fun organisers_go_first_and_form_photos_never_leak_phone_paths() = runBlocking {
        seedVisit()
        store.put(Kind.ORGANISER, "o1", null, mapOf("O01" to "015", "O02" to "Ravi", "O06" to "Gobi", "O10" to "Erode", "O11" to "TN"))
        store.put(Kind.GROWER, "g1", null, store.get("g1")!!.values + mapOf("G08" to "TS0042", "G17" to "o1"))
        val farm = File.createTempFile("farm", ".jpg").apply { writeText("jpg") }
        store.put(Kind.PLOT, "p1", "g1", store.get("p1")!!.values + mapOf("P08" to farm.path, "boundary" to "11.0,77.0;11.001,77.0;11.001,77.001;bad,data"))
        val proof = File.createTempFile("plow", ".jpg").apply { writeText("jpg") }
        store.put(Kind.VISIT, "v1", "l1", store.get("v1")!!.values + mapOf("V03" to "harvest", "PD01" to "true", "PD02" to "2026-12-01", "PD03" to proof.path))
        val report = sync.sync()
        assertEquals(0, report.failed)
        val posts = seen.filter { it.first.startsWith("POST") }.map { it.first.removePrefix("POST ") }
        assertTrue(posts.indexOf("/rest/v1/organisers") < posts.indexOf("/rest/v1/growers"))
        val grower = body("/rest/v1/growers")
        assertEquals("o1", text(grower, "organiser_id")); assertEquals("TS0042", text(grower, "farmer_code"))
        val plot = body("/rest/v1/plots")
        assertEquals("company-1/plot-p1/farm.jpg", text(plot, "photo_path"))
        assertEquals("Three good corners; the broken one is dropped", 3, (plot["boundary"] as kotlinx.serialization.json.JsonArray).size)
        assertFalse(plot.toString().contains(farm.path))
        val visit = body("/rest/v1/visits")
        assertEquals("company-1/v1/PD03-1.jpg", text(visit["data"]!!.jsonObject, "PD03"))
        assertFalse("No phone file path may reach the server", visit.toString().contains(proof.path))
        assertTrue(posts.contains("/storage/v1/object/visit-photos/company-1/v1/PD03-1.jpg"))
    }

    @Test fun a_refused_row_stays_waiting_and_the_rest_still_go() = runBlocking {
        seedVisit()
        reply = { r -> if (r.path!!.startsWith("/rest/v1/plots")) MockResponse().setResponseCode(403).setBody("""{"message":"new row violates row-level security policy"}""") else null }
        val report = sync.sync()
        assertEquals(1, report.failed); assertNotNull(report.message)
        assertFalse(store.get("p1")!!.synced)
        assertTrue(store.get("g1")!!.synced)
    }

    @Test fun an_expired_sign_in_is_renewed_once_and_retried() = runBlocking {
        store.put(Kind.GROWER, "g1", null, mapOf("G01" to "A", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true"))
        reply = { r ->
            when {
                r.path!!.startsWith("/auth/v1/token") -> MockResponse().setBody("""{"access_token":"token-2","refresh_token":"refresh-2"}""")
                r.getHeader("Authorization") == "Bearer token-1" -> MockResponse().setResponseCode(401).setBody("""{"message":"JWT expired"}""")
                else -> null
            }
        }
        val report = sync.sync()
        assertEquals(0, report.failed); assertEquals("token-2", session.accessToken); assertTrue(store.get("g1")!!.synced)
    }

    @Test fun no_connection_loses_nothing() = runBlocking {
        seedVisit()
        server.shutdown()
        val report = sync.sync()
        assertNotNull(report.message)
        assertEquals(4, store.pendingCount())
    }

    @Test fun a_wifi_login_page_or_broken_reply_does_not_crash_the_app() = runBlocking {
        seedVisit()
        for (junk in listOf("<html><body>Please log in to this WiFi</body></html>", "", "{", "null", "{\"not\":\"a list\"}", "[1,2,3]", "[{\"no_id\":1}]", "[{\"id\":null}]")) {
            reply = { r -> if (r.method == "GET") MockResponse().setBody(junk) else null }
            val report = sync.sync()            // must return, never throw
            if (!junk.startsWith("[")) assertNotNull("junk reply '$junk' was treated as a clean sync", report.message)
        }
        assertNotNull(store.get("g1"))
    }

    @Test fun odd_rows_from_the_server_are_stored_or_skipped_never_fatal() = runBlocking {
        reply = { r ->
            val path = r.path!!
            when {
                r.method != "GET" -> null
                path.startsWith("/rest/v1/hybrids") -> MockResponse().setBody("""[{"id":"h9","crop":"pumpkin","name":null,"method":7,"code":{"x":1}},{"id":42},"text",null]""")
                path.startsWith("/rest/v1/organisers") -> MockResponse().setBody("""[{"id":"o9","code":null,"name":"${"x".repeat(20000)}"},{"code":"015"}]""")
                path.startsWith("/rest/v1/lots") -> MockResponse().setBody("""[{"id":"l9","plot_id":"missing","hybrid_id":"h9","lot_code":"P26-ZZZZ","status":"bogus","stage_days":{"crossing":"soon"},"year":"x"}]""")
                path.startsWith("/rest/v1/visits") -> MockResponse().setBody("""[{"id":"v9","lot_id":"l9","visited_at":"yesterday","stage":"plowdown","data":[1,2]},{"id":"v8","lot_id":"l9","data":{"X05":{"nested":true},"V11":"ok"}}]""")
                path.startsWith("/rest/v1/crop_templates") -> MockResponse().setBody("""[{"crop":"tomato","stage_days":"oops","settings":[1]},{"crop":null}]""")
                else -> null
            }
        }
        val report = sync.sync()
        assertNull(report.message)
        assertNotNull(store.get("h9")); assertNotNull(store.get("l9")); assertNotNull(store.get("v9"))
        // The odd lot must still be readable by the screens' helper functions.
        val lot = store.get("l9")!!
        assertNotNull(app.cropgrowth.core.data.LotInfo.stages(store, lot))
        assertNotNull(app.cropgrowth.core.data.LotInfo.suggestedStage(store, lot))
        assertNotNull(app.cropgrowth.core.data.LotInfo.nextDue(store, lot))
        assertEquals(50, app.cropgrowth.core.data.LotInfo.gpsToleranceM(store, store.get("l9")!!))
    }

    @Test fun more_than_one_page_of_rows_is_fetched_whole() = runBlocking {
        fun rows(from: Int, count: Int) = (from until from + count).joinToString(",", "[", "]") { """{"id":"g$it","name":"Grower $it","village":"V","district":"D","state":"TN","consent":true}""" }
        reply = { r ->
            val path = r.path!!
            if (r.method == "GET" && path.startsWith("/rest/v1/growers")) {
                val offset = Regex("offset=(\\d+)").find(path)!!.groupValues[1].toInt()
                assertTrue("pages must be ordered by a unique column", path.contains("order=id"))
                MockResponse().setBody(when (offset) { 0 -> rows(0, 1000); 1000 -> rows(1000, 1000); else -> rows(2000, 5) })
            } else null
        }
        val report = sync.sync()
        assertNull(report.message)
        assertEquals(2005, store.list(Kind.GROWER).size)
    }

    @Test fun two_syncs_at_once_do_not_send_anything_twice() = runBlocking {
        seedVisit()
        val both = listOf(async(Dispatchers.IO) { sync.sync() }, async(Dispatchers.IO) { sync.sync() }).awaitAll()
        assertEquals("Each record is sent once in total", 4, both.sumOf { it.sent })
        assertEquals(1, seen.count { it.first == "POST /rest/v1/visits" })
        assertEquals(0, store.pendingCount())
    }

    /** One 2 MB file standing in for a large photo. Random bytes, so nothing can shrink it on the way. */
    private fun bigPhoto(): File = File.createTempFile("big", ".jpg").apply { writeBytes(java.util.Random(7).let { r -> ByteArray(2 * 1024 * 1024).also(r::nextBytes) }) }

    private fun seedBulk(visits: Int, photo: File) {
        seedVisit(); store.markSynced("v1")
        for (i in 1..visits) store.put(Kind.VISIT, "bulk-$i", "l1", mapOf("V01" to "2026-12-01T05:00:00Z", "V03" to "crossing", "V05" to "Good",
            "V06" to "${photo.path}|${photo.path}", "V12" to photo.path, "lat" to "11.0001", "lng" to "77.0", "suggested" to "crossing", "X05" to "140", "X06" to "62"))
    }

    @Test fun bulk_upload_of_2mb_photos_sends_every_file_once() = runBlocking {
        server.bodyLimit = 64 * 1024                       // keep the fake server from holding 120 MB in memory
        val sizes = java.util.Collections.synchronizedList(ArrayList<Long>())
        reply = { r -> if (r.path!!.startsWith("/storage/")) { sizes += r.bodySize; MockResponse().setResponseCode(200) } else null }
        seedBulk(20, bigPhoto())
        val started = System.currentTimeMillis()
        val report = sync.sync()
        val seconds = (System.currentTimeMillis() - started) / 1000.0
        assertEquals(0, report.failed); assertNull(report.message)
        assertEquals("20 visits x (1 selfie + 2 photos)", 60, sizes.size)
        assertTrue("every file arrives whole", sizes.all { it == 2L * 1024 * 1024 })
        assertEquals(20, seen.count { it.first == "POST /rest/v1/visits" })
        assertEquals(40, seen.count { it.first == "POST /rest/v1/visit_photos" })
        assertEquals(0, store.pendingCount())
        println("BULK: 60 files, 120 MB, $seconds s on this machine")
    }

    @Test fun a_failed_upload_mid_batch_leaves_one_visit_waiting_and_resends_nothing_else() = runBlocking {
        server.bodyLimit = 64 * 1024
        var uploads = 0
        reply = { r -> if (r.path!!.startsWith("/storage/")) { uploads++; if (uploads == 25) MockResponse().setResponseCode(500).setBody("{\"message\":\"storage is busy\"}") else MockResponse().setResponseCode(200) } else null }
        seedBulk(20, bigPhoto())
        val first = sync.sync()
        assertEquals(1, first.failed); assertEquals(1, store.pendingCount())
        assertEquals(19, seen.count { it.first == "POST /rest/v1/visits" })
        val second = sync.sync()
        assertEquals(0, second.failed); assertEquals(0, store.pendingCount())
        assertEquals("No visit row is ever sent twice", 20, seen.count { it.first == "POST /rest/v1/visits" })
    }

    @Test fun a_photo_deleted_from_the_phone_does_not_block_the_visit() = runBlocking {
        seedVisit()
        store.put(Kind.VISIT, "v1", "l1", store.get("v1")!!.values + mapOf("V06" to "/no/such/file.jpg|", "V12" to "/gone.jpg"))
        val report = sync.sync()
        assertEquals(0, report.failed); assertTrue(store.get("v1")!!.synced)
        assertFalse(body("/rest/v1/visits").toString().contains("/no/such"))
    }

    @Test fun boundary_text_is_parsed_safely() {
        assertEquals(0, app.cropgrowth.core.data.corners("").size)
        assertEquals(0, app.cropgrowth.core.data.corners(";;;,,,;abc,def;999,999;11").size)
        assertEquals(2, app.cropgrowth.core.data.corners("11.0,77.0;NaN,77;11.1,77.1;Infinity,1").size)
    }

    @Test fun hostile_server_rows_cannot_overwrite_unsynced_work() = runBlocking {
        store.put(Kind.GROWER, "g1", null, mapOf("G01" to "Mine, not synced", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true"))
        reply = { r ->
            if (r.method == "GET" && r.path!!.startsWith("/rest/v1/growers")) MockResponse().setBody("""[{"id":"g1","name":"Overwritten","village":"x","district":"y","state":"KA","consent":true}]""")
            else if (r.method == "POST" && r.path!!.startsWith("/rest/v1/growers")) MockResponse().setResponseCode(500).setBody("oops")
            else null
        }
        sync.sync()
        assertEquals("Mine, not synced", store.get("g1")!!["G01"])
    }
}
