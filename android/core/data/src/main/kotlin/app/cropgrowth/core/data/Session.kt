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
    /** "Ravi Kumar · E-104": the name and employee ID the admin gave, once the person has confirmed them. */
    var person: String? get() = prefs.getString("person", null); set(v) = prefs.edit().putString("person", v).apply()
    var lastSync: Long get() = prefs.getLong("last_sync", 0); set(v) = prefs.edit().putLong("last_sync", v).apply()

    /**
     * The company's name and logo, shown at the top of the sign-in and lock screens. They are kept after
     * sign-out, so the person signing in again still sees whose app this is. A fresh install has none yet.
     */
    private val brandDir = java.io.File(context.applicationContext.filesDir, "brand")
    val brandTick = MutableStateFlow(0)
    val brandName: String? get() = prefs.getString("brand_name", null)
    /** Where the logo sits on the server. A new upload has a new path, which is how the phone knows to fetch it again. */
    val brandLogoPath: String? get() = prefs.getString("brand_logo", null)
    val brandLogo: java.io.File? get() = java.io.File(brandDir, "logo").takeIf { brandLogoPath != null && it.exists() }
    fun saveBrandName(name: String) { if (name != brandName) { prefs.edit().putString("brand_name", name).apply(); brandTick.value++ } }
    fun saveLogo(path: String?, bytes: ByteArray?) {
        val file = java.io.File(brandDir, "logo")
        if (path == null || bytes == null || bytes.isEmpty()) { file.delete(); prefs.edit().remove("brand_logo").apply() }
        else { brandDir.mkdirs(); file.writeBytes(bytes); prefs.edit().putString("brand_logo", path).apply() }
        brandTick.value++
    }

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
        val device = deviceId; val name = brandName; val logo = brandLogoPath
        prefs.edit().clear().putString("device", device).apply {
            if (name != null) putString("brand_name", name)
            if (logo != null) putString("brand_logo", logo)
        }.apply()
        signedIn.value = false
    }
}
