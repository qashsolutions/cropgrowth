package app.cropgrowth.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.abs

/**
 * A signature is kept as its pen strokes in a 600 by 200 box: "M40 120 L52 118 L70 96 M...".
 * It is small text, so it syncs with the record. There is no picture file.
 */
object Signature {
    const val W = 600; const val H = 200; const val MAX = 7900
    fun parse(text: String): List<List<Pair<Int, Int>>> {
        val out = ArrayList<MutableList<Pair<Int, Int>>>(); val t = text.trim().split(" ").filter { it.isNotBlank() }
        var i = 0
        while (i + 1 < t.size) {
            val x = t[i].drop(1).toIntOrNull(); val y = t[i + 1].toIntOrNull()
            if (x != null && y != null && (t[i][0] == 'M' || t[i][0] == 'L')) { if (t[i][0] == 'M' || out.isEmpty()) out.add(ArrayList()); out.last().add(x to y) }
            i += 2
        }
        return out.filter { it.size >= 2 }
    }
    fun text(strokes: List<List<Pair<Int, Int>>>): String =
        strokes.filter { it.size >= 2 }.joinToString(" ") { s -> s.mapIndexed { n, (x, y) -> (if (n == 0) "M" else "L") + x + " " + y }.joinToString(" ") }
}

private fun DrawScope.drawStrokes(strokes: List<List<Pair<Int, Int>>>) {
    val sx = size.width / Signature.W; val sy = size.height / Signature.H
    for (s in strokes) for (n in 1 until s.size)
        drawLine(Color.Black, Offset(s[n - 1].first * sx, s[n - 1].second * sy), Offset(s[n].first * sx, s[n].second * sy), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
}

/** A box the person signs in with a finger. Saved when the finger lifts. */
@Composable
fun SignaturePad(label: String, value: String, error: String?, onChange: (String) -> Unit) {
    var strokes by remember { mutableStateOf(Signature.parse(value)) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f).background(Color.White, RoundedCornerShape(12.dp))
                .border(1.dp, if (error != null) Palette.Warn else Palette.Mut, RoundedCornerShape(12.dp))
                .semantics { contentDescription = "Signature box" }
                .pointerInput(Unit) {
                    fun point(o: Offset) = (o.x * Signature.W / size.width).toInt().coerceIn(0, Signature.W) to (o.y * Signature.H / size.height).toInt().coerceIn(0, Signature.H)
                    detectDragGestures(
                        onDragStart = { o -> strokes = strokes + listOf(listOf(point(o))) },
                        onDrag = { change, _ ->
                            val p = point(change.position); val last = strokes.last().last()
                            // Skip points a hair apart, and stop when the text is as long as the server takes.
                            if (abs(p.first - last.first) + abs(p.second - last.second) >= 4 && Signature.text(strokes).length < Signature.MAX)
                                strokes = strokes.dropLast(1) + listOf(strokes.last() + p)
                        },
                        onDragEnd = { onChange(Signature.text(strokes)) },
                    )
                },
        ) { Canvas(Modifier.matchParentSize()) { drawStrokes(strokes) } }
        if (strokes.any { it.size >= 2 }) TextButton(onClick = { strokes = emptyList(); onChange("") }) {
            Icon(AppIcons.Close, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Clear signature")
        }
        ErrorLine(error)
    }
}

/** A saved signature, drawn. */
@Composable
fun SignatureView(value: String, modifier: Modifier = Modifier) {
    val strokes = remember(value) { Signature.parse(value) }
    Canvas(modifier.fillMaxWidth().aspectRatio(3f).background(Color.White, RoundedCornerShape(12.dp)).semantics { contentDescription = "Signature" }) { drawStrokes(strokes) }
}

/** QR codes are worked out on the phone, so a receipt can be made with no signal. */
object Qr {
    fun matrix(text: String): List<BooleanArray> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        return List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
    }
}

@Composable
fun QrView(text: String, modifier: Modifier = Modifier) {
    val m = remember(text) { Qr.matrix(text) }
    Canvas(modifier.size(168.dp).background(Color.White).padding(10.dp).semantics { contentDescription = "QR code" }) {
        val cell = size.width / m.size
        for (y in m.indices) for (x in m[y].indices) if (m[y][x]) drawRect(Color.Black, Offset(x * cell, y * cell), androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f))
    }
}
