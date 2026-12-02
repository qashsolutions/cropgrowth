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
    /**
     * The template for a crop. A crop this app version does not know (added on the server later)
     * gets a plain default instead of a crash; the admin's own stage days still apply on top.
     */
    fun template(crop: String): CropTemplate = crops[crop] ?: CropTemplate(crop, "N03", 0, crops.values.first().stages)
    /** The name to show for a crop key. Unknown keys are shown tidied up, never as "null". */
    fun label(crop: String): String = CROP_LABEL[crop] ?: crop.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** Reads {"crossing":[30,70], ...}. Keeps the order given. */
    fun parseStages(o: JsonObject): Map<String, IntRange> =
        o.entries.associate { (k, v) -> k to (v.jsonArray[0].jsonPrimitive.int..v.jsonArray[1].jsonPrimitive.int) }

    /** Crop key -> the name shown on screen, e.g. bitter_gourd -> Bitter gourd. */
    val CROP_LABEL: Map<String, String> by lazy { root["labels"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content } }
    val CROPS: List<String> get() = crops.keys.toList()
    fun cropKey(label: String): String = CROP_LABEL.entries.firstOrNull { it.value.equals(label, ignoreCase = true) }?.key ?: label.lowercase().replace(' ', '_')
    /** The seed company's own codes (rule R11): crop key -> 2 letters, season name -> 2 digits. */
    val CROP_CODE: Map<String, String> by lazy { root["codes"]!!.jsonObject["crop"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content } }
    val SEASON_CODE: Map<String, String> by lazy { root["codes"]!!.jsonObject["season"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content } }
    val STAGE_LABEL = mapOf(
        "nursery" to "Nursery", "sowing" to "Sowing", "vegetative" to "Vegetative",
        "crossing" to "Crossing", "preharvest" to "Pre-harvest", "harvest" to "Harvest",
    )
    /** The first stage differs: okra is sown direct, tomato and chilli start in a nursery. */
    fun firstStage(crop: String) = if (crops[crop]?.day0Field == "S01") "sowing" else "nursery"
    fun stageOrder(crop: String) = listOf(firstStage(crop), "vegetative", "crossing", "preharvest", "harvest")
    /** Field group shown on a visit at this stage. A harvest-stage visit records plow down; pickings have their own screen. */
    fun visitGroup(stage: String): String = if (stage == "harvest") "plowdown" else stage
}
