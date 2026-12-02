package app.cropgrowth

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import app.cropgrowth.core.data.AccessText
import app.cropgrowth.core.data.LotInfo
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.cropgrowth.core.ui.CropTheme

class MainActivity : FragmentActivity() {
    private lateinit var graph: AppGraph
    private var unlocked by mutableStateOf(false)
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = AppGraph.get(applicationContext)
        setContent {
            CropTheme {
                val signedIn by graph.session.signedIn.collectAsState()
                val planTick by graph.session.accessTick.collectAsState()
                val ended = remember(planTick, signedIn) { graph.session.access?.let { AccessText.blocked(it.state(LotInfo.today())) } }
                when {
                    !signedIn -> SignInScreen(graph) { unlocked = true }     // a fresh sign-in counts as unlocked
                    ended != null -> AccessEndedScreen(graph, ended)
                    !unlocked -> LockScreen(::unlock)
                    else -> AppNav(graph)
                }
            }
        }
        if (graph.session.signedIn.value) unlock()
    }

    /** Lock again after a minute away. Short trips out (camera, a permission box) do not ask again. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) leftAt = System.currentTimeMillis()
        // Anything still waiting goes up in the background once there is a network.
        if (graph.session.signedIn.value && graph.store.pendingCount() > 0) runCatching { SyncWorker.schedule(this) }
    }

    override fun onStart() {
        super.onStart()
        if (leftAt != 0L && System.currentTimeMillis() - leftAt > 60_000 && graph.session.signedIn.value) { unlocked = false; unlock() }
        leftAt = 0L
    }

    /**
     * Face, fingerprint or the phone's own PIN before the app opens.
     * A phone with no screen lock at all cannot be asked, so it is let in; how strictly
     * this can be required differs by phone model (CLAUDE.md, "Not verified yet").
     */
    private fun unlock() {
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) { unlocked = true; return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked = true }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Cropgrowth").setSubtitle("Use your face, finger or PIN").setAllowedAuthenticators(allowed).build())
    }
}
