package app.cropgrowth.core.data

import app.cropgrowth.templates.Templates

/**
 * One place for "does this row match what was typed", used by every search box.
 * Every word typed must appear somewhere in the row's text. Case does not matter. Nothing typed matches everything.
 */
object Find {
    fun matches(query: String, vararg text: String?): Boolean {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val hay = text.filterNotNull().joinToString(" ").lowercase()
        return words.all { it in hay }
    }

    fun growerText(store: Store, g: Record): Array<String?> {
        val o = store.get(g["G17"])
        return arrayOf(g["G01"], g["G02"], g["G03"], g["G04"], g["G05"], g["G08"], g["G12"], o?.get("O01"), o?.get("O02"))
    }

    fun organiserText(o: Record): Array<String?> = arrayOf(o["O01"], o["O02"], o["O06"], o["O07"], o["O10"], o["O11"], o["O13"])

    /** A lot is found by its ID, crop, hybrid, season, and by its grower, plot, village, district, state and organiser. */
    fun lotText(store: Store, lot: Record): Array<String?> {
        val g = LotInfo.grower(store, lot)
        return arrayOf(lot["C11"], Templates.label(LotInfo.crop(store, lot)), LotInfo.hybridName(store, lot), lot["C01"], lot["C02"], LotInfo.plot(store, lot)?.get("P01")) +
            (g?.let { growerText(store, it) } ?: emptyArray())
    }
}
