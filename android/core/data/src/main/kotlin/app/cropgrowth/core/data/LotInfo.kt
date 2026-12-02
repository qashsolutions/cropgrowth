package app.cropgrowth.core.data

import app.cropgrowth.core.rules.Rules
import app.cropgrowth.templates.Templates
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Read-only answers about a lot, worked out from the phone's own data with the fixed rules. */
object LotInfo {
    private val INDIA: ZoneId = ZoneId.of("Asia/Kolkata")
    fun today(): LocalDate = LocalDate.now(INDIA)
    fun dateOf(instantOrDate: String): LocalDate? =
        runCatching { Instant.parse(instantOrDate).atZone(INDIA).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(instantOrDate.take(10)) }.getOrNull()

    fun crop(store: Store, lot: Record): String = lot["C03"].lowercase().ifBlank { store.get(lot["C04"])?.get("crop").orEmpty() }.ifBlank { "tomato" }

    /** Defaults in order: this lot's own days, the admin's days for the crop, the built-in days. */
    fun stages(store: Store, lot: Record): Map<String, IntRange> {
        val crop = crop(store, lot)
        val saved = lot["stage_days"].ifBlank { store.get("template-$crop")?.get("stage_days").orEmpty() }
        return runCatching { Templates.parseStages(Json.parseToJsonElement(saved).jsonObject).takeIf { it.isNotEmpty() } }.getOrNull()
            ?: Templates.crops.getValue(crop).stages
    }

    fun gpsToleranceM(store: Store, lot: Record): Int =
        runCatching { Json.parseToJsonElement(store.get("template-${crop(store, lot)}")!!["settings"]).jsonObject["gps_tolerance_m"]!!.jsonPrimitive.content.toInt() }
            .getOrDefault(Templates.gpsToleranceM)

    fun day(lot: Record, on: LocalDate = today()): Int? = dateOf(lot["day0"])?.let { Rules.daysAfterStart(it, on) }

    fun suggestedStage(store: Store, lot: Record, on: LocalDate = today()): String =
        Rules.suggestedStage(day(lot, on), stages(store, lot), Templates.firstStage(crop(store, lot)))

    fun visits(store: Store, lotId: String): List<Record> = store.list(Kind.VISIT, lotId).sortedByDescending { it["V01"] }
    fun lastVisit(store: Store, lotId: String): LocalDate? = visits(store, lotId).firstOrNull()?.let { dateOf(it["V01"]) }

    /** R4. Seven days after the last visit. A lot with no visit yet is due now. */
    fun nextDue(store: Store, lot: Record): LocalDate =
        lastVisit(store, lot.id)?.let { Rules.nextVisitDue(it, Templates.visitIntervalDays) }
            ?: Instant.ofEpochMilli(lot.createdAt).atZone(INDIA).toLocalDate()

    fun plot(store: Store, lot: Record): Record? = lot.parentId?.let(store::get)
    fun grower(store: Store, lot: Record): Record? = plot(store, lot)?.parentId?.let(store::get)
    fun title(store: Store, lot: Record): String = listOf(grower(store, lot)?.get("G01"), plot(store, lot)?.get("P01")).filter { !it.isNullOrBlank() }.joinToString(" · ")
    fun hybridName(store: Store, lot: Record): String = store.get(lot["C04"])?.get("name").orEmpty()
}
