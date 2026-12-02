import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.cropgrowth.AppGraph
import app.cropgrowth.SyncWorker
import app.cropgrowth.core.data.Kind
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The background job that syncs with the app closed. */
@RunWith(RobolectricTestRunner::class)
class SyncWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var server: MockWebServer
    private lateinit var graph: AppGraph
    private var posts = 0

    @Before fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "POST" && !request.path!!.contains("/rpc/")) posts++      // the plan check is not a save
                return if (request.method == "GET") MockResponse().setBody("[]") else MockResponse().setResponseCode(201)
            }
        }
        server.start()
        graph = AppGraph(context, server.url("/").toString().replace("localhost", "127.0.0.1"), "publishable", localTestServer = true)
        graph.store.clear()
        AppGraph.replaceForTest(graph)
    }
    @After fun stop() { AppGraph.replaceForTest(null); runCatching { server.shutdown() }; graph.store.close() }

    private fun signIn() {
        graph.session.accessToken = "t"; graph.session.userId = "officer-1"; graph.session.companyId = "company-1"; graph.session.markSignedIn()
    }
    private fun waitingGrower() = graph.store.put(Kind.GROWER, "g1", null, mapOf("G01" to "A", "G02" to "V", "G03" to "D", "G04" to "TN", "G06" to "true"))
    private fun run(): ListenableWorker.Result = runBlocking { TestListenableWorkerBuilder<SyncWorker>(context).build().doWork() }

    @Test fun sends_waiting_work_with_no_screen_open() {
        signIn(); waitingGrower()
        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(0, graph.store.pendingCount()); assertEquals(1, posts)
    }

    @Test fun asks_to_be_run_again_when_the_network_fails() {
        signIn(); waitingGrower()
        server.shutdown()
        assertEquals(ListenableWorker.Result.retry(), run())
        assertEquals("Nothing is lost", 1, graph.store.pendingCount())
    }

    @Test fun does_nothing_when_signed_out_or_nothing_waits() {
        waitingGrower()                                   // not signed in
        assertEquals(ListenableWorker.Result.success(), run()); assertEquals(0, posts)
        signIn(); graph.store.clear()                     // signed in, nothing waiting
        assertEquals(ListenableWorker.Result.success(), run()); assertEquals(0, posts)
        assertTrue(graph.session.signedIn.value)
    }
}
