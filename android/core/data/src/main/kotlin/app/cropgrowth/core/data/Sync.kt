package app.cropgrowth.core.data

import app.cropgrowth.templates.Fields
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.Instant
import java.util.UUID

data class SyncReport(val sent: Int, val failed: Int, val message: String?)

/**
 * The one door between the phone's database and the server.
 * PlainSync below is a simple stand-in. PowerSync is the planned engine; when it
 * arrives it implements this interface and nothing else in the app changes.
 */
interface SyncEngine {
    suspend fun sync(): SyncReport
}

/** How one kind of record maps to a server table: field id -> column. */
private class Table(val name: String, val parentColumn: String?, val ownerColumn: String?, val columns: List<Pair<String, String>>)

private val TABLES = mapOf(
    Kind.ORGANISER to Table("organisers", null, "created_by", listOf("O01" to "code", "O02" to "name", "O03" to "address1", "O04" to "address2", "O05" to "village_code", "O06" to "village",
        "O07" to "taluk", "O08" to "taluk_code", "O09" to "district_code", "O10" to "district", "O11" to "state", "O12" to "pincode", "O13" to "mobile", "O14" to "email")),
    Kind.GROWER to Table("growers", null, "created_by", listOf("G01" to "name", "G02" to "village", "G03" to "district", "G04" to "state", "G05" to "phone", "G06" to "consent", "G07" to "consent_at",
        "G08" to "farmer_code", "G09" to "address1", "G10" to "address2", "G11" to "village_code", "G12" to "taluk", "G13" to "taluk_code", "G14" to "district_code", "G15" to "pincode", "G16" to "email", "G17" to "organiser_id")),
    Kind.PLOT to Table("plots", "grower_id", "created_by", listOf("P01" to "name", "lat" to "pin_lat", "lng" to "pin_lng", "acc" to "pin_accuracy_m", "P03" to "area", "P04" to "soil", "P05" to "irrigation", "P06" to "previous_crop", "photo_path" to "photo_path")),
    Kind.LOT to Table("lots", "plot_id", "created_by", listOf("C04" to "hybrid_id", "C11" to "lot_code", "C01" to "season", "C02" to "year", "C05" to "female_parent_lot_id", "C06" to "male_parent_lot_id", "C07" to "female_seed_g", "C08" to "male_seed_g", "C09" to "contracted_area", "C10" to "expected_yield_kg", "C12" to "seed_issued_on", "day0" to "day0", "sample_plants" to "sample_plants", "status" to "status")),
    Kind.NOTE to Table("notes", "visit_id", null, listOf("CN01" to "category", "CN02" to "body")),
    Kind.PICKING to Table("pickings", "lot_id", "created_by", listOf("H02" to "picking_no", "H01" to "picked_on", "H03" to "fruit_kg", "H04" to "tagged_only", "H05" to "quality", "H06" to "remarks")),
    Kind.RECEIPT to Table("seed_receipts", "lot_id", "created_by", listOf("R06" to "received_at", "R03" to "received_on", "R01" to "seed_kg", "R02" to "moisture_pct", "R04" to "method", "R05" to "ferment_hours",
        "R07" to "handed_by", "R08" to "handed_name", "R09" to "signature")),
    Kind.LAB to Table("lab_results", "lot_id", "created_by", listOf("L01" to "germination_pct", "L02" to "purity_pct", "L03" to "result", "L04" to "tested_on", "L05" to "remarks")),
)
/** A picking keeps each quality rating under this prefix plus the check's id. */
const val QC = "QC:"
/** ... and the remark for that rating under this one. */
const val QN = "QN:"
private val LOWER = setOf("quality", "result", "crop_condition")
private val VISIT_COLUMNS = setOf("V01", "V03", "V04", "V05", "V06", "V12", "lat", "lng", "acc", "suggested", "on_site")

private fun toServer(column: String, value: String): String = when {
    column in LOWER -> value.lowercase()
    column == "received_at" -> if (value.startsWith("Farm")) "farm" else "company_point"
    else -> value
}
private fun fromServer(column: String, value: String): String = when {
    column in LOWER -> value.replaceFirstChar { it.uppercase() }
    column == "received_at" -> if (value == "farm") "Farm" else "Company point"
    else -> value
}
/** "lat,lng;lat,lng" -> pairs. Anything malformed is dropped. */
fun corners(text: String): List<Pair<Double, Double>> = text.split(";").mapNotNull { p ->
    val c = p.split(","); val lat = c.getOrNull(0)?.toDoubleOrNull(); val lng = c.getOrNull(1)?.toDoubleOrNull()
    if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) lat to lng else null
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

class PlainSync(private val api: Api, private val store: Store, private val session: Session,
                private val access: AccessCheck = AccessCheck(api, session)) : SyncEngine {
    private var sent = 0
    private var failed = 0
    private var firstError: String? = null

    private val running = Mutex()

    /** Only one sync runs at a time. A second request while one is running is simply skipped. */
    override suspend fun sync(): SyncReport {
        if (!running.tryLock()) return SyncReport(0, 0, null)
        try { return syncOnce() } finally { running.unlock() }
    }

    private suspend fun syncOnce(): SyncReport {
        sent = 0; failed = 0; firstError = null
        if (session.companyId == null) return SyncReport(0, 0, "Sign in first.")
        // Rule R16: check the plan first. If it has ended, nothing is sent; the work stays on the phone.
        access.refresh()
        session.access?.let { AccessText.blocked(it.state(LotInfo.today())) }?.let { return SyncReport(0, 0, it) }
        try {
            pullLists()
            for (kind in listOf(Kind.ORGANISER, Kind.GROWER, Kind.PLOT, Kind.LOT)) pushSimple(kind)
            pushDay0()
            pushVisits()
            for (kind in listOf(Kind.NOTE, Kind.PICKING, Kind.RECEIPT, Kind.LAB)) pushSimple(kind)
            pullWork()
            session.lastSync = System.currentTimeMillis()
        } catch (e: ApiException) {
            return SyncReport(sent, failed, e.message)
        } catch (e: Exception) {
            // Whatever the server sent, the app keeps running and the work stays on the phone.
            return SyncReport(sent, failed, "Sync stopped. Try again.")
        }
        if (failed > 0 && session.access?.storageFull == true) return SyncReport(sent, failed, "Photo storage is full. Ask your office.")
        return SyncReport(sent, failed, firstError)
    }

    private suspend fun attempt(record: Record, work: suspend () -> Unit) {
        try { work(); store.markSynced(record.id); sent++ }
        catch (e: ApiException) {
            if (e.message.orEmpty().startsWith("No connection")) throw e   // stop: nothing more will go through
            failed++; if (firstError == null) firstError = e.message
        }
    }

    private suspend fun pushSimple(kind: String) {
        val table = TABLES.getValue(kind)
        for (r in store.unsynced(kind)) attempt(r) {
            // A plot may carry a farm photo (P08): the file goes up first, then the row points at it.
            val farmPhoto = if (kind == Kind.PLOT) r["P08"].split("|").firstOrNull { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() } else null
            val farmPath = farmPhoto?.let { "${session.companyId}/plot-${r.id}/farm.jpg".also { path -> api.upload("visit-photos", path, farmPhoto) } }
            api.insert(table.name, buildJsonObject {
                put("id", r.id); put("company_id", session.companyId)
                table.parentColumn?.let { put(it, r.parentId) }
                table.ownerColumn?.let { put(it, session.userId) }
                for ((field, column) in table.columns) r[field].takeIf { it.isNotBlank() }?.let { put(column, toServer(column, it)) }
                farmPath?.let { put("photo_path", it) }
                if (kind == Kind.PICKING || kind == Kind.RECEIPT) put("device_id", session.deviceId)
                // The quality ratings of a picking (H07) are kept as "QC:<check id>" values and sent as one object.
                if (kind == Kind.PICKING) r.values.filterKeys { it.startsWith(QC) }.filterValues { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { rated ->
                    put("checks", buildJsonObject { for ((k, v) in rated) put(k.removePrefix(QC), v) })
                    // The remark for each rated check (H09), sent the same way.
                    r.values.filterKeys { it.startsWith(QN) && (QC + it.removePrefix(QN)) in rated }.filterValues { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { notes ->
                        put("check_notes", buildJsonObject { for ((k, v) in notes) put(k.removePrefix(QN), v) })
                    }
                }
                // The walked boundary (P07) is stored as "lat,lng;lat,lng" and sent as a list of pairs.
                if (kind == Kind.PLOT) corners(r["boundary"]).takeIf { it.size >= 3 }?.let { points ->
                    put("boundary", JsonArray(points.map { (lat, lng) -> JsonArray(listOf(JsonPrimitive(lat), JsonPrimitive(lng))) }))
                }
            })
        }
    }

    /** Day 0 added after the lot had already synced goes up through its own server function. */
    private suspend fun pushDay0() {
        for (lot in store.list(Kind.LOT).filter { it.synced && it["day0_push"] == "1" }) {
            try {
                api.rpc("set_lot_day0", buildJsonObject { put("p_lot", lot.id); put("p_day0", lot["day0"]) })
                store.put(Kind.LOT, lot.id, lot.parentId, lot.values - "day0_push", synced = true)
                sent++
            } catch (e: ApiException) {
                if (e.message.orEmpty().startsWith("No connection")) throw e
                failed++; if (firstError == null) firstError = e.message
            }
        }
    }

    /** A visit goes up as: selfie and photos first, then the visit row, then the photo rows. */
    private suspend fun pushVisits() {
        for (r in store.unsynced(Kind.VISIT)) attempt(r) {
            val folder = "${session.companyId}/${r.id}"
            val selfie = r["V12"].split("|").firstOrNull { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
            val selfiePath = selfie?.let { "$folder/selfie.jpg".also { path -> api.upload("visit-selfies", path, selfie) } }
            val photos = r["V06"].split("|").filter { it.isNotBlank() }.map(::File).filter { it.exists() }
            var paths = photos.mapIndexed { i, file -> "$folder/photo-${i + 1}.jpg".also { api.upload("visit-photos", it, file) } }
            // Photo fields inside the stage form (isolation photo, plow-down photo) go up the same way.
            val extra = HashMap<String, List<String>>()
            for ((key, value) in r.values) {
                if (key in VISIT_COLUMNS || Fields.byId(key)?.type != "photo") continue
                val files = value.split("|").filter { it.isNotBlank() }.map(::File).filter { it.exists() }
                extra[key] = files.mapIndexed { i, file -> "$folder/$key-${i + 1}.jpg".also { api.upload("visit-photos", it, file) } }
            }
            paths = paths + extra.values.flatten()
            api.insert("visits", buildJsonObject {
                put("id", r.id); put("company_id", session.companyId); put("lot_id", r.parentId); put("officer_id", session.userId)
                put("device_id", session.deviceId)          // the server takes field work only from the phone bound to this account
                put("visited_at", r["V01"].ifBlank { Instant.ofEpochMilli(r.createdAt).toString() })
                r["lat"].toDoubleOrNull()?.let { put("lat", it) }
                r["lng"].toDoubleOrNull()?.let { put("lng", it) }
                r["acc"].toDoubleOrNull()?.let { put("accuracy_m", it) }
                put("stage", r["V03"]); r["suggested"].takeIf { it.isNotBlank() }?.let { put("suggested_stage", it) }
                r["V04"].takeIf { it.isNotBlank() }?.let { put("override_reason", it) }
                put("crop_condition", r["V05"].lowercase())
                selfiePath?.let { put("selfie_path", it) }
                put("data", buildJsonObject {
                    for ((key, value) in r.values) {
                        if (key in VISIT_COLUMNS || value.isBlank()) continue
                        val type = Fields.byId(key)?.type ?: continue          // only real field ids go in
                        when (type) {
                            "photo" -> extra[key]?.let { put(key, it.joinToString("|")) }   // server paths, never the phone's file paths
                            "int", "number" -> value.toDoubleOrNull()?.let { n -> if (type == "int") put(key, n.toLong()) else put(key, n) }
                            "bool" -> put(key, value == "true")
                            else -> put(key, value)
                        }
                    }
                })
            })
            for (path in paths) api.insert("visit_photos", buildJsonObject {
                put("id", UUID.nameUUIDFromBytes(path.toByteArray()).toString())
                put("company_id", session.companyId); put("visit_id", r.id); put("path", path)
            })
        }
    }

    /** Lists the admin keeps: hybrids, parent seed lots, crop settings. */
    private suspend fun pullLists() {
        for (row in api.select("hybrids", "select=id,crop,name,method,code,female_code,male_code")) (row as? JsonObject)?.let { o ->
            store.putPulled(Kind.HYBRID, o.text("id") ?: return@let, null, mapOf("crop" to o.text("crop").orEmpty(), "name" to o.text("name").orEmpty(), "method" to o.text("method").orEmpty(),
                "code" to o.text("code").orEmpty(), "female_code" to o.text("female_code").orEmpty(), "male_code" to o.text("male_code").orEmpty()))
        }
        // Officers may not read the parent seed table (its stock is the admin's); they get the lot numbers only.
        for (row in (api.rpc("my_parent_lots") as? JsonArray).orEmpty()) (row as? JsonObject)?.let { o ->
            store.putPulled(Kind.PARENT_LOT, o.text("id") ?: return@let, o.text("hybrid_id"), mapOf("kind" to o.text("kind").orEmpty(), "lot_number" to o.text("lot_number").orEmpty()))
        }
        for (row in api.select("crop_templates", "select=crop,stage_days,settings", order = "crop")) (row as? JsonObject)?.let { o ->
            store.putPulled(Kind.TEMPLATE, "template-" + (o.text("crop") ?: return@let), null, mapOf(
                "crop" to o.text("crop").orEmpty(), "stage_days" to (o["stage_days"]?.toString() ?: ""), "settings" to (o["settings"]?.toString() ?: "")))
        }
        pullChecks()
        pullCompany()
    }

    /** The company's name and logo, for the top of the sign-in and lock screens and the seed receipt. */
    private suspend fun pullCompany() {
        // Officers may not read the company row (plan, dates, seats); they get the name and logo only.
        for (row in (api.rpc("my_brand") as? JsonArray).orEmpty()) (row as? JsonObject)?.let { o ->
            val name = o.text("name").orEmpty(); val path = o.text("logo_path")?.takeIf { it.isNotBlank() }
            session.saveBrandName(name)
            // The picture is fetched only when the admin has put up a new one. A failed fetch never stops a sync.
            if (path != session.brandLogoPath) runCatching { session.saveLogo(path, path?.let { api.publicFile("company-logos", it) }) }
            store.putPulled(Kind.COMPANY, o.text("id") ?: return@let, null, mapOf("name" to name, "logo" to session.brandLogo?.path.orEmpty()))
        }
    }

    /** The company's quality checks, in the admin's order. Checks no longer on the server are dropped from the phone's list. */
    private suspend fun pullChecks() {
        for (row in api.select("quality_checks", "select=id,label,hint,sort,weight,active,good_text,fair_text,poor_text,note_hint")) (row as? JsonObject)?.let { o ->
            store.putPulled(Kind.CHECK, o.text("id") ?: return@let, null, mapOf("label" to o.text("label").orEmpty(), "hint" to o.text("hint").orEmpty(),
                "sort" to o.text("sort").orEmpty(), "weight" to o.text("weight").orEmpty(), "active" to o.text("active").orEmpty(),
                "Good" to o.text("good_text").orEmpty(), "Fair" to o.text("fair_text").orEmpty(), "Poor" to o.text("poor_text").orEmpty(), "note_hint" to o.text("note_hint").orEmpty()))
        }
    }

    /** Field work already on the server, e.g. after a new phone or when an admin reassigns growers. */
    private suspend fun pullWork() {
        for (kind in listOf(Kind.ORGANISER, Kind.GROWER, Kind.PLOT, Kind.LOT, Kind.PICKING, Kind.RECEIPT, Kind.LAB)) {
            val table = TABLES.getValue(kind)
            for (row in api.select(table.name)) {
                val o = row as? JsonObject ?: continue
                val values = HashMap<String, String>()
                for ((field, column) in table.columns) o.text(column)?.let { values[field] = fromServer(column, it) }
                if (kind == Kind.PICKING) {
                    (o["checks"] as? JsonObject)?.forEach { (k, v) -> (v as? JsonPrimitive)?.let { values[QC + k] = it.content } }
                    (o["check_notes"] as? JsonObject)?.forEach { (k, v) -> (v as? JsonPrimitive)?.let { values[QN + k] = it.content } }
                    o.text("quality_score")?.let { values["H08"] = it }
                }
                if (kind == Kind.LOT) {
                    store.get(values["C04"].orEmpty())?.let { values["C03"] = it["crop"] }
                    o["stage_days"]?.takeIf { it !is JsonNull }?.let { values["stage_days"] = it.toString() }
                }
                val id = o.text("id") ?: continue
                if (kind == Kind.LOT && store.get(id)?.get("day0_push") == "1") continue   // a day 0 is still waiting to go up
                store.putPulled(kind, id, table.parentColumn?.let { o.text(it) }, values)
            }
        }
        for (row in api.select("visits", "select=id,lot_id,visited_at,stage,crop_condition,on_site,data")) {
            val o = row as? JsonObject ?: continue
            val values = hashMapOf("V01" to o.text("visited_at").orEmpty(), "V03" to o.text("stage").orEmpty(),
                "V05" to fromServer("crop_condition", o.text("crop_condition").orEmpty()), "on_site" to o.text("on_site").orEmpty())
            (o["data"] as? JsonObject)?.forEach { (k, v) -> (v as? JsonPrimitive)?.let { values[k] = it.content } }
            store.putPulled(Kind.VISIT, o.text("id") ?: continue, o.text("lot_id"), values)
        }
    }
}
