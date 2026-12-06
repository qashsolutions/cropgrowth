package app.cropgrowth.core.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * One saved thing on the phone. [values] are keyed by field id from spec/fields.csv
 * (plus a few local keys such as lat, lng, day0). "Forms are data."
 */
class Record(
    val kind: String, val id: String, val parentId: String?,
    val values: Map<String, String>, val synced: Boolean, val createdAt: Long,
) {
    operator fun get(key: String): String = values[key].orEmpty()
}

object Kind {
    const val GROWER = "grower"; const val PLOT = "plot"; const val LOT = "lot"; const val VISIT = "visit"
    const val NOTE = "note"; const val PICKING = "picking"; const val RECEIPT = "receipt"; const val LAB = "lab"
    const val ORGANISER = "organiser"
    const val HYBRID = "hybrid"; const val PARENT_LOT = "parent_lot"; const val TEMPLATE = "template"
    const val COMPANY = "company"      // the company's name, for the receipt heading; read-only here
    const val CHECK = "check"          // the company's quality checks for a picking (rule R18); set by the admin, read-only here
}

/**
 * The on-phone database. Everything is written here first, so the app works with no signal.
 * A sync engine (see SyncEngine) moves rows to the server later.
 */
class Store(context: Context) : SQLiteOpenHelper(context.applicationContext, "cropgrowth.db", null, 1) {
    /** Bumps on every write. Screens watch it to refresh. */
    val changes = MutableStateFlow(0)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("create table records (id text primary key, kind text not null, parent_id text, data text not null, synced integer not null default 0, created_at integer not null)")
        db.execSQL("create index records_kind on records (kind, parent_id)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit   // additive changes only

    fun newId(): String = UUID.randomUUID().toString()   // build rule 7: ids are made on the phone

    fun put(kind: String, id: String, parentId: String?, values: Map<String, String>, synced: Boolean = false, createdAt: Long? = null) {
        val keep = createdAt ?: get(id)?.createdAt ?: System.currentTimeMillis()
        writableDatabase.insertWithOnConflict("records", null, ContentValues().apply {
            put("id", id); put("kind", kind); put("parent_id", parentId); put("data", encode(values))
            put("synced", if (synced) 1 else 0); put("created_at", keep)
        }, SQLiteDatabase.CONFLICT_REPLACE)
        changes.value++
    }

    /** Saves a row that came from the server. Never overwrites something still waiting to sync. */
    fun putPulled(kind: String, id: String, parentId: String?, values: Map<String, String>) {
        val local = get(id)
        if (local != null && !local.synced) return
        put(kind, id, parentId, values, synced = true, createdAt = local?.createdAt)
    }

    fun get(id: String): Record? = query("id = ?", arrayOf(id)).firstOrNull()
    fun list(kind: String, parentId: String? = null): List<Record> =
        if (parentId == null) query("kind = ?", arrayOf(kind)) else query("kind = ? and parent_id = ?", arrayOf(kind, parentId))
    fun unsynced(kind: String): List<Record> = query("kind = ? and synced = 0", arrayOf(kind))
    fun pendingCount(): Int = readableDatabase.rawQuery("select count(*) from records where synced = 0", null).use { it.moveToFirst(); it.getInt(0) }
    fun markSynced(id: String) {
        writableDatabase.execSQL("update records set synced = 1 where id = ?", arrayOf(id)); changes.value++
    }
    fun clear() { writableDatabase.execSQL("delete from records"); changes.value++ }

    private fun query(where: String, args: Array<String>): List<Record> =
        readableDatabase.rawQuery("select kind, id, parent_id, data, synced, created_at from records where $where order by created_at", args).use { c ->
            val out = ArrayList<Record>()
            while (c.moveToNext()) out += Record(c.getString(0), c.getString(1), c.getString(2), decode(c.getString(3)), c.getInt(4) == 1, c.getLong(5))
            out
        }

    private fun encode(values: Map<String, String>) = JsonObject(values.mapValues { JsonPrimitive(it.value) }).toString()
    private fun decode(text: String): Map<String, String> = Json.parseToJsonElement(text).jsonObject.mapValues { it.value.jsonPrimitive.content }
}

/**
 * The website link printed inside a receipt's QR code (rule R19). Blank until the product domain is bought:
 * the QR then holds the receipt number and check code as plain text. Set it to "https://cropgrowth.app" once the
 * domain is live; the check page is already built at /check.
 */
const val RECEIPT_LINK = ""
