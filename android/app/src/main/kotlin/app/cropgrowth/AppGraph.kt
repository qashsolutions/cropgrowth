package app.cropgrowth

import android.content.Context
import app.cropgrowth.core.data.Api
import app.cropgrowth.core.data.Auth
import app.cropgrowth.core.data.PlainSync
import app.cropgrowth.core.data.Session
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.data.SyncEngine

/** The few long-lived objects, made once. Swap PlainSync for PowerSync here, and nowhere else. */
class AppGraph(context: Context) {
    val store = Store(context)
    val session = Session(context)
    val api = Api(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY, session)
    val auth = Auth(api, session, store, java.io.File(context.filesDir, "photos"))
    val sync: SyncEngine = PlainSync(api, store, session)
}
