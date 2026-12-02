package app.cropgrowth.templates

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class CropTemplate(val crop: String, val day0Field: String, val nurseryDays: Int, val stages: Map<String, IntRange>)

/** Built-in defaults from spec/crop_templates.json. Admin and officer values override them. */
object Templates {
    private val root: JsonObject by lazy {
        Json.parseToJsonElement(Templates::class.java.getResourceAsStream("/spec/crop_templates.json")!!.bufferedReader().readText()).jsonObject
    }
    val visitIntervalDays: Int by lazy { root["visit_interval_days"]!!.jsonPrimitive.int }
    val samplePlants: Int by lazy { root["sample_plants"]!!.jsonPrimitive.int }
    val gpsToleranceM: Int by lazy { root["gps_tolerance_m"]!!.jsonPrimitive.int }
    val crops: Map<String, CropTemplate> by lazy {
        root["crops"]!!.jsonObject.mapValues { (crop, v) ->
            val o = v.jsonObject
            CropTemplate(crop, o["day0"]!!.jsonPrimitive.content, o["nursery_days"]!!.jsonPrimitive.int, parseStages(o["stages"]!!.jsonObject))
        }
    }
    /** Reads {"crossing":[30,70], ...}. Keeps the order given. */
    fun parseStages(o: JsonObject): Map<String, IntRange> =
        o.entries.associate { (k, v) -> k to (v.jsonArray[0].jsonPrimitive.int..v.jsonArray[1].jsonPrimitive.int) }

    val CROPS = listOf("tomato", "chilli", "okra")
    val CROP_LABEL = mapOf("tomato" to "Tomato", "chilli" to "Chilli", "okra" to "Okra")
    val STAGE_LABEL = mapOf(
        "nursery" to "Nursery", "sowing" to "Sowing", "vegetative" to "Vegetative",
        "crossing" to "Crossing", "preharvest" to "Pre-harvest", "harvest" to "Harvest",
    )
    /** The first stage differs: okra is sown direct, tomato and chilli start in a nursery. */
    fun firstStage(crop: String) = if (crop == "okra") "sowing" else "nursery"
    fun stageOrder(crop: String) = listOf(firstStage(crop), "vegetative", "crossing", "preharvest", "harvest")
    /** Field group shown on a visit at this stage. Harvest pickings have their own screen. */
    fun visitGroup(stage: String): String? = if (stage == "harvest") null else stage
}
