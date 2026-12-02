package app.cropgrowth.templates

/** One row of spec/fields.csv. A field exists only if it is listed there. */
data class FieldDef(
    val id: String, val group: String, val name: String, val type: String,
    val validation: String, val required: String, val crops: String,
) {
    val mandatory get() = required == "M"
    val auto get() = required == "Auto"
    val options: List<String> get() = if (type == "enum") validation.substringBefore(" (").split("|").map { it.trim() } else emptyList()
    fun appliesTo(crop: String?) = crops == "all" || crop == null || crops.split("|").contains(crop)
}

object Fields {
    val all: List<FieldDef> by lazy {
        val text = Fields::class.java.getResourceAsStream("/spec/fields.csv")!!.bufferedReader().readText()
        text.lines().drop(1).filter { it.isNotBlank() }.map { line ->
            val c = line.split(",", limit = 7).map { it.trim() }
            FieldDef(c[0], c[1], c[2], c[3], c[4], c[5], c[6])
        }
    }
    private val index by lazy { all.associateBy { it.id } }
    fun byId(id: String): FieldDef? = index[id]
    fun get(vararg ids: String): List<FieldDef> = ids.mapNotNull { index[it] }
    /** Fields of one group that the officer fills in, for one crop. */
    fun group(group: String, crop: String? = null): List<FieldDef> =
        all.filter { it.group == group && !it.auto && it.appliesTo(crop) }
}
