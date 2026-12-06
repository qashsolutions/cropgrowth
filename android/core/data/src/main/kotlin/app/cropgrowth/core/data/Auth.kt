package app.cropgrowth.core.data

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class SignIn { OK, NO_INVITE, OTHER_PHONE }

/** Who the server says this account is: the details the admin typed with the invite. */
class Identity(val first: String, val last: String, val employeeId: String, val email: String, val company: String) {
    val name get() = "$first $last".trim()
    /** "Ravi Kumar · E-104", for the Sync tab and the receipt. */
    val label get() = listOf(name, employeeId).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * Sign-in sits behind this one class, so passkeys can replace the email code later
 * without touching any screen (see CLAUDE.md, "Not verified yet").
 */
class Auth(private val api: Api, private val session: Session, private val store: Store, private val photosDir: java.io.File) {
    suspend fun sendCode(email: String) = api.sendCode(email.trim().lowercase())

    suspend fun signIn(email: String, code: String): SignIn {
        val mail = email.trim().lowercase()
        api.verify(mail, code.trim())
        session.email = mail
        // 1. Turn the invite into an account. 2. Bind this phone. 3. Read who we are.
        val invite = (api.rpc("accept_invite") as? JsonPrimitive)?.content ?: "none"
        if (invite == "none") { session.clear(); return SignIn.NO_INVITE }
        val device = (api.rpc("register_device", buildJsonObject { put("p_device", session.deviceId) }) as? JsonPrimitive)?.content
        if (device == "blocked") { session.clear(); return SignIn.OTHER_PHONE }
        val me = api.select("profiles", "select=company_id,role&id=eq.${session.userId}").firstOrNull()?.jsonObject
            ?: run { session.clear(); return SignIn.NO_INVITE }
        session.companyId = me["company_id"]?.jsonPrimitive?.content
        session.role = me["role"]?.jsonPrimitive?.content
        runCatching { api.rpc("log_sign_in", buildJsonObject { put("p_device", session.deviceId) }) }
        // When the admin gave a name, the person must say "yes, this is me" before the app opens (confirm or reject below).
        pending = runCatching { identity() }.getOrNull()?.takeIf { it.name.isNotBlank() }
        if (pending == null) session.markSignedIn()
        return SignIn.OK
    }

    /** Set after a good code when there is a name to confirm. The screen shows it and calls confirm() or reject(). */
    var pending: Identity? = null
        private set
    fun confirm() { pending?.let { session.person = it.label }; pending = null; session.markSignedIn() }
    fun reject() { pending = null; signOut() }

    private suspend fun identity(): Identity? {
        val o = (api.rpc("my_identity") as? kotlinx.serialization.json.JsonArray)?.firstOrNull()?.jsonObject ?: return null
        fun text(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        return Identity(text("first_name"), text("last_name"), text("employee_id"), text("email"), text("company"))
    }

    /** Signing out removes this phone's copy, photos and selfies included. Unsynced work would be lost, so the screen warns first. */
    fun signOut() {
        store.clear(); session.clear()
        photosDir.listFiles()?.forEach { it.delete() }
    }
}
