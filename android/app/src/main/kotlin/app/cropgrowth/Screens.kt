package app.cropgrowth

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import app.cropgrowth.core.ui.SectionTitle
import app.cropgrowth.core.data.Identity
import app.cropgrowth.core.ui.BrandHeader
import app.cropgrowth.core.data.Session
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.cropgrowth.core.data.AccessText
import app.cropgrowth.core.data.ApiException
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.SignIn
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.ErrorLine
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.TextInput
import app.cropgrowth.feature.growers.AddGrowerScreen
import app.cropgrowth.feature.growers.AddOrganiserScreen
import app.cropgrowth.feature.growers.AddPlotScreen
import app.cropgrowth.feature.growers.GrowerDetailScreen
import app.cropgrowth.feature.growers.GrowersScreen
import app.cropgrowth.feature.growers.OrganiserDetailScreen
import app.cropgrowth.feature.search.SearchScreen
import app.cropgrowth.feature.harvest.PickingScreen
import app.cropgrowth.feature.harvest.ReceiptScreen
import app.cropgrowth.feature.harvest.ReceiptViewScreen
import app.cropgrowth.feature.lab.LabScreen
import app.cropgrowth.feature.lots.LotDetailScreen
import app.cropgrowth.feature.lots.NewLotScreen
import app.cropgrowth.feature.visits.VisitScreen
import app.cropgrowth.feature.visits.VisitsScreen
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** The company's logo and name, once this phone has signed in to it. Nothing on a fresh install. */
@Composable
fun Brand(session: Session) {
    val tick by session.brandTick.collectAsState()
    val name = remember(tick) { session.brandName }
    if (!name.isNullOrBlank()) BrandHeader(name, remember(tick) { session.brandLogo })
}

/** The app opens only after a face, finger or PIN check. A phone with no screen lock is told to set one. */
@Composable
fun LockScreen(session: Session? = null, noLock: Boolean = false, onSettings: () -> Unit = {}, onUnlock: () -> Unit) {
    Page(if (noLock) "Set a screen lock" else "Cropgrowth is locked", top = { session?.let { Brand(it) } }) {
        if (noLock) {
            IconLine(AppIcons.Alert, "This phone has no screen lock.", Palette.Warn, bold = true)
            Hint("Add a face, finger or PIN lock first.")
            ActionButton("Open phone settings", AppIcons.Lock, onSettings)
            ActionButton("Try again", AppIcons.Sync, onUnlock, primary = false)
        } else {
            Hint("Use your face, finger or PIN.")
            ActionButton("Unlock", AppIcons.Lock, onUnlock)
        }
    }
}

@Composable
fun SignInScreen(graph: AppGraph, onSignedIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var who by remember { mutableStateOf<Identity?>(null) }      // after a good code: the name to confirm
    fun run(work: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { work() } catch (e: ApiException) { error = e.message } catch (e: Exception) { error = "Something went wrong. Try again." }
            busy = false
        }
    }
    Page("Sign in", top = { Brand(graph.session) }) {
        if (!graph.api.configured) ErrorLine("The app is not set up yet.")
        val person = who
        if (person != null) {
            // The server has checked the code. Now the person checks the server: is this the right account?
            SectionTitle(AppIcons.User, "Is this you?")
            Card {
                Text("Name: ${person.name}"); Text("Employee ID: ${person.employeeId}"); Text("Email: ${person.email}"); Text("Company: ${person.company}")
            }
            ActionButton("Yes, this is me", AppIcons.Check, { graph.auth.confirm(); onSignedIn(); run { graph.sync.sync() } }, enabled = !busy)
            ActionButton("This is not me", AppIcons.Close, { graph.auth.reject(); who = null; sent = false; code = ""; error = "Signed out. Tell your admin." }, primary = false)
            Hint("Wrong details? Tell your admin.")
        } else {
            TextInput("Work email", email, null, { email = it.trim() }, KeyboardType.Email, readOnly = sent)
            if (!sent) {
                ActionButton(if (busy) "Sending" else "Email me a code", AppIcons.Mail, { run { graph.auth.sendCode(email); sent = true } }, enabled = !busy && email.contains("@"))
                Hint("Use the email your admin invited.")
            } else {
                Hint("We sent a code. Check your email.")
                TextInput("Code from the email", code, null, { code = it.filter(Char::isDigit) }, KeyboardType.Number)
                ActionButton(if (busy) "Checking" else "Sign in", AppIcons.Check, {
                    run {
                        when (graph.auth.signIn(email, code)) {
                            SignIn.OK -> { val p = graph.auth.pending; if (p != null) who = p else { onSignedIn(); graph.sync.sync() } }
                            SignIn.NO_INVITE -> { error = "This email has no invite."; sent = false; code = "" }
                            SignIn.OTHER_PHONE -> { error = "This account is on another phone. Ask your admin."; sent = false; code = "" }
                        }
                    }
                }, enabled = !busy && code.length >= 6)
                // For a typing mistake: go back and correct the address. Only the invited email will ever work.
                ActionButton("Fix the email", AppIcons.Back, { sent = false; code = ""; error = null }, primary = false)
            }
        }
        ErrorLine(error)
    }
}

@Composable
fun SyncScreen(graph: AppGraph, bottomBar: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val tick by graph.store.changes.collectAsState()
    val waiting = remember(tick) { graph.store.pendingCount() }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    Page("Sync", bottomBar = bottomBar) {
        Card {
            if (waiting == 0) IconLine(AppIcons.Check, "All saved to the server", Palette.Green, bold = true)
            else IconLine(AppIcons.Clock, if (waiting == 1) "1 item is waiting" else "$waiting items are waiting", Palette.Warn, bold = true)
            val last = graph.session.lastSync
            IconLine(AppIcons.Sync, if (last == 0L) "Never synced" else "Last sync " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)))
        }
        ActionButton(if (busy) "Syncing" else "Sync now", AppIcons.Sync, {
            busy = true; result = null; problem = null
            scope.launch {
                val r = graph.sync.sync()
                busy = false
                result = if (r.sent > 0) "${r.sent} sent." else if (r.failed == 0 && r.message == null) "Up to date." else null
                problem = r.message ?: if (r.failed > 0) "${r.failed} did not go. Try again." else null
            }
        }, enabled = !busy)
        graph.session.access?.let { AccessText.grace(it, LotInfo.today()) }?.let { IconLine(AppIcons.Clock, it, Palette.Warn, bold = true) }
        result?.let { IconLine(AppIcons.Check, it, Palette.Green, bold = true) }
        ErrorLine(problem)
        Hint("Your work is safe on this phone. It syncs when you have signal.")

        graph.session.person?.takeIf { it.isNotBlank() }?.let { IconLine(AppIcons.User, it, bold = true) }
        IconLine(AppIcons.Mail, graph.session.email.orEmpty())
        if (!confirm) ActionButton("Sign out", AppIcons.Out, { if (waiting > 0) confirm = true else graph.auth.signOut() }, primary = false)
        else {
            ErrorLine(if (waiting == 1) "1 item is not synced. It will be lost." else "$waiting items are not synced. They will be lost.")
            ActionButton("Sign out anyway", AppIcons.Out, { graph.auth.signOut() }, primary = false)
            ActionButton("Stay signed in", AppIcons.Back, { confirm = false })
        }
    }
}

private val TABS = listOf(Triple("visits", "Visits", AppIcons.Calendar), Triple("growers", "Growers", AppIcons.User), Triple("search", "Search", AppIcons.Search), Triple("sync", "Sync", AppIcons.Sync))

@Composable
private fun Tabs(nav: NavHostController) {
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar(containerColor = Color.White) {
        for ((route, label, icon) in TABS) NavigationBarItem(
            selected = current == route, icon = { Icon(icon, null) }, label = { Text(label) },
            onClick = { if (current != route) nav.navigate(route) { popUpTo("visits"); launchSingleTop = true } },
        )
    }
}

/**
 * Syncs without being asked: when the network comes back, and a few seconds after something is saved.
 * Work is always written to the phone first, so a failed attempt loses nothing and is tried again later.
 * With the app closed, SyncWorker does the same job in the background.
 */
@Composable
private fun AutoSync(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { scope.launch { graph.sync.sync() } }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }
    val tick by graph.store.changes.collectAsState()
    LaunchedEffect(tick) {
        if (graph.store.pendingCount() == 0) return@LaunchedEffect
        runCatching { SyncWorker.schedule(context) }   // covers the app being closed before the send below
        delay(5_000)                      // let a burst of saves settle, then send them together
        graph.sync.sync()
    }
}

/** The app module is the only place that knows every feature. Features never call each other. */
@Composable
fun AppNav(graph: AppGraph) {
    val nav = rememberNavController()
    val store = graph.store
    val role = graph.session.role
    val bar: @Composable () -> Unit = { Tabs(nav) }
    LaunchedEffect(Unit) { graph.sync.sync() }   // quiet sync when the app opens
    AutoSync(graph)
    NavHost(nav, startDestination = "visits") {
        composable("visits") { VisitsScreen(store, { nav.navigate("lot/$it") }, bar) }
        composable("growers") { GrowersScreen(store, { nav.navigate("grower/$it") }, { nav.navigate("grower-add") }, { nav.navigate("organiser-add") }, bar, { nav.navigate("organiser/$it") }) }
        composable("search") { SearchScreen(store, { nav.navigate("grower/$it") }, { nav.navigate("organiser/$it") }, { nav.navigate("lot/$it") }, bar) }
        composable("organiser/{id}") { e ->
            OrganiserDetailScreen(store, e.arguments?.getString("id").orEmpty(), { nav.popBackStack() }, { nav.navigate("grower/$it") }, { nav.navigate("lot/$it") })
        }
        composable("organiser-add") { AddOrganiserScreen(store, { nav.popBackStack() }) { nav.popBackStack() } }
        composable("sync") { SyncScreen(graph, bar) }
        composable("grower-add") { AddGrowerScreen(store, { nav.popBackStack() }) { id -> nav.popBackStack(); nav.navigate("grower/$id") } }
        composable("grower/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            GrowerDetailScreen(store, id, { nav.popBackStack() }, { nav.navigate("plot-add/$id") }, { nav.navigate("lot-new/$it") }, { nav.navigate("lot/$it") })
        }
        composable("plot-add/{growerId}") { e -> AddPlotScreen(store, e.arguments?.getString("growerId").orEmpty(), { nav.popBackStack() }) { nav.popBackStack() } }
        composable("lot-new/{plotId}") { e ->
            NewLotScreen(store, e.arguments?.getString("plotId").orEmpty(), { nav.popBackStack() }) { id -> nav.popBackStack(); nav.navigate("lot/$id") }
        }
        composable("lot/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            LotDetailScreen(store, id, role, { nav.popBackStack() }, { nav.navigate("visit/$id") }, { nav.navigate("picking/$id") }, { nav.navigate("receipt/$id") }, { nav.navigate("lab/$id") }, { nav.navigate("receipt-view/$it") })
        }
        composable("visit/{lotId}") { e -> VisitScreen(store, e.arguments?.getString("lotId").orEmpty(), { nav.popBackStack() }) { nav.popBackStack() } }
        composable("picking/{lotId}") { e -> PickingScreen(store, e.arguments?.getString("lotId").orEmpty(), { nav.popBackStack() }) { nav.popBackStack() } }
        // Saving a receipt opens it, ready to share with the grower or organiser.
        composable("receipt/{lotId}") { e -> ReceiptScreen(store, e.arguments?.getString("lotId").orEmpty(), { nav.popBackStack() }, officer = graph.session.person?.takeIf { it.isNotBlank() } ?: graph.session.email.orEmpty()) { id -> nav.popBackStack(); nav.navigate("receipt-view/$id") } }
        composable("receipt-view/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            ReceiptViewScreen(store, id, { nav.popBackStack() }) { nav.navigate("receipt-edit/$id") }
        }
        composable("receipt-edit/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            ReceiptScreen(store, store.get(id)?.parentId.orEmpty(), { nav.popBackStack() }, receiptId = id, officer = graph.session.person?.takeIf { it.isNotBlank() } ?: graph.session.email.orEmpty()) { nav.popBackStack(); nav.popBackStack(); nav.navigate("receipt-view/$id") }
        }
        composable("lab/{lotId}") { e -> LabScreen(store, e.arguments?.getString("lotId").orEmpty(), role, { nav.popBackStack() }) { nav.popBackStack() } }
    }
}
