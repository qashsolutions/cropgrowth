package app.cropgrowth.core.data

import app.cropgrowth.core.rules.Rules
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/**
 * The plan facts the phone keeps between syncs, so rule R16 can be worked out with no signal:
 * an officer whose company's trial or plan has ended is stopped even when offline.
 */
data class AccessFacts(
    val suspended: Boolean, val needsSubscription: Boolean, val trialEnds: LocalDate?, val paidUntil: LocalDate?,
    val graceDays: Int, val storageFull: Boolean, val planLabel: String,
) {
    fun state(today: LocalDate): String = Rules.accessState(suspended, needsSubscription, trialEnds, paidUntil, graceDays, today)
    fun graceEnd(): LocalDate? = trialEnds?.let { Rules.graceEnd(it, paidUntil, graceDays) }
    fun text() = listOf(suspended, needsSubscription, trialEnds ?: "", paidUntil ?: "", graceDays, storageFull, planLabel.replace("|", " ")).joinToString("|")

    companion object {
        fun parse(text: String): AccessFacts? = runCatching {
            val p = text.split("|")
            AccessFacts(p[0].toBoolean(), p[1].toBoolean(), date(p[2]), date(p[3]), p[4].toInt(), p[5].toBoolean(), p[6])
        }.getOrNull()

        /** Reads the reply of the my_access server function. Anything that is not the expected shape gives null. */
        fun from(o: JsonObject): AccessFacts? {
            fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            val trial = date(s("trial_ends_on").orEmpty()) ?: return null
            return AccessFacts(s("suspended") == "true", s("needs_subscription") != "false", trial, date(s("paid_until").orEmpty()),
                s("grace_days")?.toIntOrNull()?.coerceIn(0, 60) ?: 10, s("storage_full") == "true", s("plan_label").orEmpty().take(30))
        }
        private fun date(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
    }
}

/** Words for the officer. Sentences of 8 words or fewer. */
object AccessText {
    fun blocked(state: String): String? = when (state) {
        "suspended" -> "This account is paused. Ask your office."
        "trial_ended" -> "Your trial has ended. Ask your office."
        "plan_ended" -> "Your plan has ended. Ask your office."
        else -> null
    }
    fun grace(facts: AccessFacts, today: LocalDate): String? {
        if (facts.state(today) != "grace") return null
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, facts.graceEnd() ?: return null)
        return if (days <= 0L) "Plan ended. Today is the last day." else if (days == 1L) "Plan ended. 1 day left." else "Plan ended. $days days left."
    }
}

/** Asks the server about the company's plan and keeps the answer. No reply, or a junk reply, changes nothing. */
class AccessCheck(private val api: Api, private val session: Session) {
    suspend fun refresh() {
        val reply = runCatching { api.rpc("my_access") }.getOrNull() as? JsonObject ?: return
        AccessFacts.from(reply)?.let { session.access = it }
    }
}
