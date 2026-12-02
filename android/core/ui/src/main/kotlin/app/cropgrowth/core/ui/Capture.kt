package app.cropgrowth.core.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import app.cropgrowth.core.data.Fix
import app.cropgrowth.core.data.Locator
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/** Most photos one field may hold. Keeps a visit small enough to sync on a weak signal. */
const val MAX_PHOTOS = 6

/** Makes a photo small enough to sync on a weak signal (longest side about 1600 px). */
private fun shrink(file: File) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
    val longest = maxOf(bitmap.width, bitmap.height)
    val scaled = if (longest > 1600) Bitmap.createScaledBitmap(bitmap, bitmap.width * 1600 / longest, bitmap.height * 1600 / longest, true) else bitmap
    file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
}

/**
 * Takes photos with the phone's camera app. [value] holds file paths joined by "|".
 * The camera app chooses front or back; forcing the front camera needs a built-in camera screen (later).
 */
@Composable
fun PhotoField(label: String, value: String, single: Boolean, error: String?, max: Int = MAX_PHOTOS, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val paths = value.split("|").filter { it.isNotBlank() }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pending?.let(::File)
        if (ok && file != null && file.exists()) {
            runCatching { shrink(file) }
            onChange(if (single) file.path else (paths + file.path).joinToString("|"))
        }
        pending = null
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (paths.isNotEmpty()) IconLine(AppIcons.Check, if (single) "Taken" else if (paths.size == 1) "1 photo" else "${paths.size} photos", Palette.Green, bold = true)
        if (!single && paths.size >= max) Hint("$max photos is the limit.")
        else ActionButton(if (single && paths.isNotEmpty()) "Retake" else if (paths.isEmpty()) "Take photo" else "Add photo", AppIcons.Camera, {
            val file = File(File(context.filesDir, "photos").apply { mkdirs() }, UUID.randomUUID().toString() + ".jpg")
            pending = file.path
            camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", file))
        }, primary = false)
        ErrorLine(error)
    }
}

/** One tap reads the GPS. Asks for the location permission the first time. */
@Composable
fun GpsButton(label: String, done: String?, onFix: (Fix) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun read() {
        busy = true; problem = null
        scope.launch {
            val fix = Locator.current(context)
            busy = false
            when {
                fix == null -> problem = "No GPS yet. Step outside and retry."
                fix.mock -> problem = "Fake GPS is on. Turn it off."     // a mock-location app cannot stand in for being there
                else -> onFix(fix)
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) read() else problem = "Allow location to continue."
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ActionButton(if (busy) "Finding you" else label, AppIcons.Pin, {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) read()
            else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }, enabled = !busy, primary = done == null)
        if (done != null) IconLine(AppIcons.Check, done, Palette.Green, bold = true)
        ErrorLine(problem)
    }
}
