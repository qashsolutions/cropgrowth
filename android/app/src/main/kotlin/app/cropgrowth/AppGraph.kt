package app.cropgrowth

import android.content.Context
import app.cropgrowth.core.data.Api
import app.cropgrowth.core.data.Auth
import app.cropgrowth.core.data.PlainSync
import app.cropgrowth.core.data.Session
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.data.SyncEngine
import java.io.File

/**
 * The few long-lived objects, made once per app process and shared by the screens and the
 * background sync job. Swap PlainSync for PowerSync here, and nowhere else.
 */
class AppGraph(context: Context, baseUrl: String = BuildConfig.SUPABASE_URL, key: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY, localTestServer: Boolean = false) {
    val store = Store(context)
    val session = Session(context)
    val api = Api(baseUrl, key, session, localTestServer)
    val auth = Auth(api, session, store, File(context.filesDir, "photos"))
    val sync: SyncEngine = PlainSync(api, store, session)

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph = instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext).also { instance = it } }
        /** Tests put a graph that points at a fake server here. */
        fun replaceForTest(graph: AppGraph?) { instance = graph }
    }
}
