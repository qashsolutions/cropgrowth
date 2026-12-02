package app.cropgrowth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.Palette
import kotlinx.coroutines.launch

/** Shown instead of the app when the company's trial or plan has ended (rule R16). */
@Composable
fun AccessEndedScreen(graph: AppGraph, reason: String) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val waiting = graph.store.pendingCount()
    Page("Access ended") {
        Card {
            IconLine(AppIcons.Lock, reason, Palette.Warn, bold = true)
            if (waiting > 0) IconLine(AppIcons.Clock, if (waiting == 1) "1 item is safe on this phone" else "$waiting items are safe on this phone")
        }
        ActionButton(if (busy) "Checking" else "Check again", AppIcons.Sync, { busy = true; scope.launch { graph.sync.sync(); busy = false } }, enabled = !busy)
        Hint("Saved work is sent once the plan is active.")
        IconLine(AppIcons.User, graph.session.email.orEmpty())
    }
}
