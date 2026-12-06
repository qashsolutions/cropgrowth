package app.cropgrowth.core.rules

import app.cropgrowth.templates.FieldDef
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The fixed rules in spec/rules.md. No AI, no network. Same answers as the server.
 * Each rule is tested against the worked example in that file.
 */
object Rules {
    /** R1. Days after start. */
    fun daysAfterStart(day0: LocalDate, visit: LocalDate): Int = ChronoUnit.DAYS.between(day0, visit).toInt()

    /** R2. Stage whose range holds the day. Before day 0, or no day 0 yet: the first stage. Past the end: the last. */
    fun suggestedStage(day: Int?, stages: Map<String, IntRange>, firstStage: String): String {
        val real = stages.filterValues { !it.isEmpty() }          // ignore broken ranges such as [70, 30]
        if (day == null || day < 0 || real.isEmpty()) return firstStage
        real.entries.firstOrNull { day in it.value }?.let { return it.key }
        return if (day < real.values.minOf { it.first }) firstStage else real.entries.maxBy { it.value.last }.key
    }

    /** R3. A different stage needs a reason. */
    fun overrideNeedsReason(stage: String, suggested: String?) = suggested != null && stage != suggested

    /** R4. Next visit is due 7 days after the last. Overdue when today is past it. */
    fun nextVisitDue(last: LocalDate, intervalDays: Int = 7): LocalDate = last.plusDays(intervalDays.toLong())
    fun overdue(today: LocalDate, due: LocalDate) = today.isAfter(due)
    fun daysLate(today: LocalDate, due: LocalDate): Int = ChronoUnit.DAYS.between(due, today).toInt().coerceAtLeast(0)

    /** R5. Fruit set %, one decimal. Null when no flowers were tagged. */
    fun fruitSetPct(flowersTagged: Int, fruitsSet: Int): Double? =
        if (flowersTagged <= 0 || fruitsSet < 0) null else (fruitsSet * 1000.0 / flowersTagged).roundToInt() / 10.0

    /** R6. Yield against the estimate, whole number. */
    fun yieldPct(receivedKg: Double, estimateKg: Double): Int? =
        if (!receivedKg.isFinite() || !estimateKg.isFinite() || estimateKg <= 0 || receivedKg < 0) null else (receivedKg * 100.0 / estimateKg).roundToInt()

    /** R8. Distance in metres between two points (haversine). */
    fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
    fun onSite(distanceM: Double, toleranceM: Int = 50) = distanceM <= toleranceM

    /** R9. Lot status moves forward only. */
    fun nextStatus(current: String, event: String): String {
        val order = listOf("active", "harvested", "received", "tested")
        if (current !in order) return current                    // never guess from a status we do not know
        val target = when (event) { "picking" -> "harvested"; "receipt" -> "received"; "lab" -> "tested"; else -> current }
        return if (order.indexOf(target) > order.indexOf(current)) target else current
    }

    /** R12. Area in square metres inside the walked corners (lat, lng), by the shoelace formula. Null under 3 corners. */
    fun boundaryAreaM2(corners: List<Pair<Double, Double>>): Double? {
        if (corners.size < 3 || corners.any { !it.first.isFinite() || !it.second.isFinite() }) return null
        val r = 6371000.0
        val lat0 = Math.toRadians(corners.map { it.first }.average())
        val xy = corners.map { (lat, lng) -> r * cos(lat0) * Math.toRadians(lng) to r * Math.toRadians(lat) }
        var total = 0.0
        for (i in xy.indices) { val (x1, y1) = xy[i]; val (x2, y2) = xy[(i + 1) % xy.size]; total += x1 * y2 - x2 * y1 }
        return Math.round(Math.abs(total) / 2 * 10) / 10.0
    }
    val M2_PER_UNIT = mapOf("acre" to 4046.8564224, "gunta" to 101.17141056, "cent" to 40.468564224, "hectare" to 10000.0)
    fun areaIn(m2: Double, unit: String): Double = Math.round(m2 / M2_PER_UNIT.getValue(unit) * 100) / 100.0

    /** R13. The date each stage starts, and the harvest window. Empty when day 0 is not known. */
    fun stageStarts(day0: LocalDate?, stages: Map<String, IntRange>): Map<String, LocalDate> =
        if (day0 == null) emptyMap() else stages.filterValues { !it.isEmpty() }.mapValues { day0.plusDays(it.value.first.toLong()) }
    fun harvestWindow(day0: LocalDate?, stages: Map<String, IntRange>, firstPicking: LocalDate? = null): Pair<LocalDate, LocalDate>? {
        val range = stages["harvest"]?.takeIf { !it.isEmpty() } ?: return null
        if (day0 == null) return null
        return (firstPicking ?: day0.plusDays(range.first.toLong())) to day0.plusDays(range.last.toLong())
    }

    /**
     * R14. Projected seed yield and what it rests on: seed received, else the pre-harvest estimate,
     * else expected yield times the company's past ratio (only with 3 or more past records), else expected yield.
     */
    fun projectedKg(received: Double?, estimate: Double?, expected: Double?, pastRatio: Double?, pastRecords: Int): Pair<Double, String>? {
        fun round1(v: Double) = Math.round(v * 10) / 10.0
        return when {
            received != null -> round1(received) to "received"
            estimate != null -> round1(estimate) to "estimate"
            expected != null && pastRatio != null && pastRecords >= 3 -> round1(expected * pastRatio) to "history"
            expected != null -> round1(expected) to "expected"
            else -> null
        }
    }

    /** R15. Parent seed left: stock minus what was issued. Null when no stock figure was entered. */
    fun seedBalance(stockG: Double?, issuedG: List<Double>): Double? = stockG?.let { it - issuedG.sum() }

    /** R16. Business days are Monday to Friday. Public holidays are not counted out. */
    fun addBusinessDays(day: LocalDate, n: Int): LocalDate {
        var d = day; var left = n
        while (left > 0) { d = d.plusDays(1); if (d.dayOfWeek.value < 6) left-- }
        return d
    }

    /**
     * R16. Can the company use the product today? One of: suspended, active, trial, grace, plan_ended, trial_ended.
     * Work is allowed in active, trial and grace. With no trial date known yet, the answer is active.
     */
    fun accessState(suspended: Boolean, needsSubscription: Boolean, trialEnds: LocalDate?, paidUntil: LocalDate?, graceDays: Int, today: LocalDate): String {
        if (suspended) return "suspended"
        if (!needsSubscription || trialEnds == null) return "active"
        if (paidUntil != null && !paidUntil.isBefore(today)) return "active"
        if (!trialEnds.isBefore(today)) return "trial"
        if (!today.isAfter(graceEnd(trialEnds, paidUntil, graceDays))) return "grace"
        return if (paidUntil != null) "plan_ended" else "trial_ended"
    }
    fun graceEnd(trialEnds: LocalDate, paidUntil: LocalDate?, graceDays: Int): LocalDate =
        addBusinessDays(if (paidUntil != null && paidUntil.isAfter(trialEnds)) paidUntil else trialEnds, graceDays)
    fun accessAllowed(state: String) = state == "active" || state == "trial" || state == "grace"

    /** R17. A reminder goes out on day 1, 3, 5 ... after access ended, while the grace period lasts. */
    fun reminderDue(state: String, endedOn: LocalDate, today: LocalDate) =
        state == "grace" && java.time.temporal.ChronoUnit.DAYS.between(endedOn, today) % 2 == 1L

    /**
     * R18. Weighted quality score for a picking, 0 to 100, one decimal. Good 100, Fair 50, Poor 0.
     * Only rated checks count. Null when nothing is rated or the rated weights add up to zero.
     */
    /** R19. The receipt number, from the record ID, so it can be printed with no signal. Blank for a malformed ID. */
    fun receiptNo(id: String): String { val h = id.replace("-", "").uppercase(); return if (h.length < 18) "" else "R-" + h.substring(0, 5) + "-" + h.substring(5, 10) }
    /** R19. The check code printed beside the number: the last 8 characters of the ID. */
    fun receiptCode(id: String): String { val h = id.replace("-", "").uppercase(); return if (h.length < 18) "" else h.takeLast(8) }
    /** R19. What the QR code holds: a link to the check page once a website link is set, plain text until then. */
    fun receiptQr(number: String, code: String, link: String): String =
        if (link.isBlank()) "CROPGROWTH RECEIPT $number CODE $code" else link.trimEnd('/') + "/check?r=$number&c=$code"

    fun qualityScore(weights: Map<String, Int>, ratings: Map<String, String>): Double? {
        var total = 0; var points = 0
        for ((id, rating) in ratings) {
            val w = weights[id] ?: continue
            val p = when (rating) { "Good" -> 100; "Fair" -> 50; "Poor" -> 0; else -> continue }
            if (w < 0) continue
            total += w; points += w * p
        }
        return if (total <= 0) null else Math.round(points * 10.0 / total) / 10.0
    }

    /** R10. The author may edit a visit until it has synced. */
    fun canEditVisit(isAuthor: Boolean, synced: Boolean) = isAuthor && !synced

    /**
     * R7. A record cannot be completed while a mandatory field is empty or a value is invalid.
     * Returns field id -> short message. Empty map means it can be saved.
     * [values] holds what was typed, as text. [context] holds values from other records (e.g. P03).
     */
    fun validate(fields: List<FieldDef>, values: Map<String, String>, context: Map<String, String> = emptyMap()): Map<String, String> {
        val problems = LinkedHashMap<String, String>()
        fun value(id: String) = (values[id] ?: context[id])?.trim().orEmpty()
        for (f in fields) {
            if (f.auto) continue
            val v = values[f.id]?.trim().orEmpty()
            val rule = f.validation
            // "only if X01" style: the field counts only when the other one is true.
            val onlyIf = Regex("^only if ([A-Z]+\\d+)$").find(rule)?.groupValues?.get(1)
            if (onlyIf != null && value(onlyIf) != "true") continue
            if (rule.startsWith("only if") && onlyIf == null) { if (v.isEmpty()) continue }  // caller decides (e.g. V04)
            if (v.isEmpty()) { if (f.mandatory) problems[f.id] = "Needed"; continue }
            when (f.type) {
                "number", "int" -> {
                    val n = v.toDoubleOrNull()
                    if (n == null || !n.isFinite() || !Regex("^-?\\d+(\\.\\d+)?$").matches(v)) { problems[f.id] = "Enter a number"; continue }
                    if (f.type == "int" && n != Math.floor(n)) { problems[f.id] = "Whole number"; continue }
                    if (Math.abs(n) > MAX_NUMBER) { problems[f.id] = "Too large"; continue }
                    numberProblem(rule, n, ::value)?.let { problems[f.id] = it }
                }
                "date" -> {
                    if (runCatching { LocalDate.parse(v) }.isFailure) { problems[f.id] = "Pick a date"; continue }
                    Regex("^>([A-Z]+\\d+)$").find(rule)?.groupValues?.get(1)?.let { other ->
                        val o = value(other)
                        if (o.isNotEmpty() && v <= o) problems[f.id] = "Must be after ${other}"
                    }
                }
                "bool" -> if (v != "true" && v != "false") problems[f.id] = "Pick yes or no"
                          else if (rule == "must be true" && v != "true") problems[f.id] = "Must be yes"
                "enum" -> if (v !in f.options) problems[f.id] = "Pick one from the list"
                "text" -> textProblem(rule, v)?.let { problems[f.id] = it }
                "ratio" -> if (!Regex("^[1-9][0-9]{0,3}\\s*:\\s*[1-9][0-9]{0,3}$").matches(v)) problems[f.id] = "Like 4:1"
                "photo" -> if (rule.startsWith(">=")) {
                    val min = rule.removePrefix(">=").trim().toIntOrNull() ?: 1
                    if (v.split("|").count { it.isNotBlank() } < min) problems[f.id] = "Add a photo"
                }
            }
        }
        return problems
    }

    /** "N digits", "N alnum" and "email" (see spec/rules.md, R7 additions). */
    private fun textProblem(rule: String, v: String): String? {
        if (v.length > MAX_TEXT) return "Too long"
        Regex("^(\\d+) digits$").find(rule)?.let { m ->
            val n = m.groupValues[1]
            return if (Regex("^[0-9]{$n}$").matches(v)) null else "$n digits"
        }
        Regex("^(\\d+) alnum$").find(rule)?.let { m ->
            val n = m.groupValues[1]
            return if (Regex("^[A-Z0-9]{$n}$").matches(v)) null else "$n capital letters or digits"
        }
        if (rule == "email" && !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(v)) return "Not an email address"
        return null
    }

    /**
     * R11. Lot ID from the seed company's codes. Null when a code is missing or malformed,
     * so the caller falls back to the short form.
     */
    fun lotId(seasonCode: String?, year: String, cropCode: String?, hybridCode: String, organiserCode: String, farmerCode: String, farmNumber: Int): String? {
        if (seasonCode == null || cropCode == null || farmNumber !in 1..99) return null
        if (!Regex("^[0-9]{4}$").matches(year) || !Regex("^[0-9]{4}$").matches(hybridCode) ||
            !Regex("^[0-9]{3}$").matches(organiserCode) || !Regex("^[A-Z0-9]{6}$").matches(farmerCode)) return null
        return seasonCode + year.takeLast(2) + cropCode + hybridCode + organiserCode + farmerCode + farmNumber
    }
    fun shortLotId(cropKey: String, year: String, recordId: String): String =
        "${cropKey.take(1).uppercase()}${year.takeLast(2)}-${recordId.take(4).uppercase()}"

    private const val MAX_NUMBER = 1_000_000_000.0   // nothing in a seed field is this big
    private const val MAX_TEXT = 500

    private fun numberProblem(rule: String, n: Double, value: (String) -> String): String? {
        val r = rule.substringBefore(" (").trim()
        Regex("^(\\d+)-(\\d+)$").find(r)?.let { m ->
            val (lo, hi) = m.destructured
            return if (n < lo.toDouble() || n > hi.toDouble()) "Between $lo and $hi" else null
        }
        Regex("^(>=|<=|>|<)\\s*([A-Z]+\\d+|\\d+(\\.\\d+)?)$").find(r)?.let { m ->
            val op = m.groupValues[1]; val rhs = m.groupValues[2]
            val limit = rhs.toDoubleOrNull() ?: value(rhs).toDoubleOrNull() ?: return null
            val ok = when (op) { ">" -> n > limit; ">=" -> n >= limit; "<" -> n < limit; else -> n <= limit }
            val shown = if (limit == Math.floor(limit)) limit.toInt().toString() else limit.toString()
            return if (ok) null else when (op) { ">" -> "More than $shown"; ">=" -> "$shown or more"; "<" -> "Less than $shown"; else -> "$shown or less" }
        }
        if (r == "4 digits" && (n < 1000 || n > 9999)) return "4 digits"
        return null
    }
}
