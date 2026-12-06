package app.cropgrowth.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val code: Int = 0) : Exception(message)

private const val PAGE = 1000
private const val MAX_ROWS = 200_000

/**
 * Talks to Supabase over HTTPS. Uses only the project URL and the publishable key;
 * the database's row-level security decides what this user may read or write.
 */
class Api(private val baseUrl: String, private val key: String, private val session: Session, private val localTestServer: Boolean = false) {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()
    /** Real servers must be https. Plain http is accepted only for a test server on this same machine. */
    val configured get() = key.isNotBlank() && (baseUrl.startsWith("https://") || (localTestServer && baseUrl.startsWith("http://127.0.0.1")))

    /** A public file, such as the company logo. Reading it needs no sign-in. */
    suspend fun publicFile(bucket: String, path: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url("$baseUrl/storage/v1/object/public/$bucket/$path").build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiException("Could not load the file.", r.code)
            r.body?.bytes() ?: ByteArray(0)
        }
    }

    /**
     * Asks Supabase Auth to email a 6-digit code. A first-time officer has no account yet, so one may be made here;
     * the server's "only invited" hook refuses any email an admin has not invited (migration 0033).
     */
    suspend fun sendCode(email: String) {
        send("POST", "/auth/v1/otp", buildJsonObject { put("email", email); put("create_user", true) }.body(), auth = false)
    }

    suspend fun verify(email: String, code: String) {
        val text = send("POST", "/auth/v1/verify", buildJsonObject { put("type", "email"); put("email", email); put("token", code) }.body(), auth = false)
        parse(text) { saveTokens(it.jsonObject) }
        if (session.accessToken == null || session.userId == null) throw ApiException("Sign-in did not finish. Try again.")
    }

    suspend fun rpc(name: String, args: JsonObject = JsonObject(emptyMap())): JsonElement {
        val text = send("POST", "/rest/v1/rpc/$name", args.body())
        return if (text.isBlank()) JsonNull else parse(text) { it }
    }

    /**
     * Reads every row, page by page. The server gives at most 1,000 rows per request,
     * and a large company has more than that. [order] must be a unique column so no row is skipped.
     */
    suspend fun select(table: String, query: String = "select=*", order: String = "id"): JsonArray {
        val all = ArrayList<JsonElement>()
        var offset = 0
        while (offset < MAX_ROWS) {
            val page = parse(send("GET", "/rest/v1/$table?$query&order=$order&limit=$PAGE&offset=$offset", null)) { it.jsonArray }
            all.addAll(page)
            if (page.size < PAGE) break
            offset += PAGE
        }
        return JsonArray(all)
    }

    /** Insert that is safe to repeat: a row already there is left alone. */
    suspend fun insert(table: String, row: JsonObject) {
        send("POST", "/rest/v1/$table", row.body(), prefer = "resolution=ignore-duplicates,return=minimal")
    }

    suspend fun upload(bucket: String, path: String, file: File) {
        try {
            send("POST", "/storage/v1/object/$bucket/$path", file.asRequestBody("image/jpeg".toMediaType()))
        } catch (e: ApiException) {
            if (e.code != 409 && !e.message.orEmpty().contains("exists", ignoreCase = true)) throw e   // already uploaded is fine
        }
    }

    /** A reply that is not the JSON we expect (a Wi-Fi login page, a cut-off download) becomes a plain error, never a crash. */
    private fun <T> parse(text: String, read: (JsonElement) -> T): T =
        try { read(Json.parseToJsonElement(text)) } catch (e: Exception) { throw ApiException("The server sent a bad reply. Try again.") }

    private fun JsonObject.body(): RequestBody = toString().toRequestBody(jsonType)

    private suspend fun send(method: String, path: String, body: RequestBody?, auth: Boolean = true, prefer: String? = null): String = withContext(Dispatchers.IO) {
        if (!configured) throw ApiException("The app is not set up. Add the server address.")
        fun attempt(): Pair<Int, String> {
            val b = Request.Builder().url(baseUrl.trimEnd('/') + path).header("apikey", key)
            b.header("Authorization", "Bearer " + (if (auth) session.accessToken ?: key else key))
            if (prefer != null) b.header("Prefer", prefer)
            b.method(method, body)
            try {
                http.newCall(b.build()).execute().use { return it.code to (it.body?.string().orEmpty()) }
            } catch (e: IOException) {
                throw ApiException("No connection. Try again later.")
            }
        }
        var (code, text) = attempt()
        if (code == 401 && auth && refresh()) { val again = attempt(); code = again.first; text = again.second }
        if (code !in 200..299) throw ApiException(errorText(text, code), code)
        text
    }

    private fun refresh(): Boolean {
        val token = session.refreshToken ?: return false
        val req = Request.Builder().url(baseUrl.trimEnd('/') + "/auth/v1/token?grant_type=refresh_token")
            .header("apikey", key).post(buildJsonObject { put("refresh_token", token) }.body()).build()
        return try {
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return false
                runCatching { saveTokens(Json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject) }.isSuccess && session.accessToken != null
            }
        } catch (e: IOException) { false }
    }

    private fun saveTokens(o: JsonObject) {
        session.accessToken = o["access_token"]?.jsonPrimitive?.content
        session.refreshToken = o["refresh_token"]?.jsonPrimitive?.content
        (o["user"] as? JsonObject)?.get("id")?.jsonPrimitive?.content?.let { session.userId = it }
    }

    private fun errorText(text: String, code: Int): String {
        val o = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        val msg = listOf("message", "msg", "error_description", "error").firstNotNullOfOrNull { (o?.get(it) as? JsonPrimitive)?.content }
        return msg ?: "Something went wrong ($code)."
    }
}
