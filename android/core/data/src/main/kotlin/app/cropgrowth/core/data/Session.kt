package app.cropgrowth.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/** Who is signed in on this phone. Kept in app-private storage. */
class Session(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)
    val signedIn = MutableStateFlow(prefs.getString("access", null) != null && prefs.getString("company", null) != null)

    var accessToken: String? get() = prefs.getString("access", null); set(v) = prefs.edit().putString("access", v).apply()
    var refreshToken: String? get() = prefs.getString("refresh", null); set(v) = prefs.edit().putString("refresh", v).apply()
    var userId: String? get() = prefs.getString("user", null); set(v) = prefs.edit().putString("user", v).apply()
    var email: String? get() = prefs.getString("email", null); set(v) = prefs.edit().putString("email", v).apply()
    var companyId: String? get() = prefs.getString("company", null); set(v) = prefs.edit().putString("company", v).apply()
    var role: String? get() = prefs.getString("role", null); set(v) = prefs.edit().putString("role", v).apply()
    var lastSync: Long get() = prefs.getLong("last_sync", 0); set(v) = prefs.edit().putLong("last_sync", v).apply()

    /** What the server last said about the company's plan (see Access.kt). Null until the first check. */
    var access: AccessFacts?
        get() = prefs.getString("plan_facts", null)?.let(AccessFacts::parse)
        set(v) { prefs.edit().putString("plan_facts", v?.text()).apply(); accessTick.value++ }
    val accessTick = MutableStateFlow(0)

    /**
     * One id per install, used for the one-account-one-phone rule.
     * A reinstall makes a new id; an admin must then free the account.
     * Not tamper-proof on its own: Play Integrity is the later hardening step.
     */
    val deviceId: String
        get() = prefs.getString("device", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("device", it).apply() }

    fun markSignedIn() { signedIn.value = true }
    fun clear() {
        val device = deviceId
        prefs.edit().clear().putString("device", device).apply()
        signedIn.value = false
    }
}
