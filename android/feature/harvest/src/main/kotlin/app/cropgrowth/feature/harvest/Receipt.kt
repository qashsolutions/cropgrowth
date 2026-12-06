package app.cropgrowth.feature.harvest

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.cropgrowth.core.data.Kind
import app.cropgrowth.core.data.LotInfo
import app.cropgrowth.core.data.RECEIPT_LINK
import app.cropgrowth.core.data.Record
import app.cropgrowth.core.data.Store
import app.cropgrowth.core.rules.Rules
import app.cropgrowth.core.ui.ActionButton
import app.cropgrowth.core.ui.AppIcons
import app.cropgrowth.core.ui.Card
import app.cropgrowth.core.ui.ErrorLine
import app.cropgrowth.core.ui.Hint
import app.cropgrowth.core.ui.IconLine
import app.cropgrowth.core.ui.Page
import app.cropgrowth.core.ui.Palette
import app.cropgrowth.core.ui.Qr
import app.cropgrowth.core.ui.QrView
import app.cropgrowth.core.ui.Signature
import app.cropgrowth.core.ui.SignatureView
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Everything a seed receipt says, worked out once. The screen and the PDF both draw from this. */
class ReceiptDoc(
    val company: String, val number: String, val code: String, val rows: List<Pair<String, String>>,
    val qr: String, val signature: String, val signedBy: String, val synced: Boolean, val logo: String = "",
)

private fun day(iso: String) = runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(iso)

fun receiptDoc(store: Store, r: Record, link: String = RECEIPT_LINK): ReceiptDoc {
    val lot = store.get(r.parentId.orEmpty()); val plot = lot?.let { store.get(it.parentId.orEmpty()) }; val grower = plot?.let { store.get(it.parentId.orEmpty()) }
    val number = Rules.receiptNo(r.id); val code = Rules.receiptCode(r.id)
    val crop = lot?.let { LotInfo.crop(store, it) }.orEmpty().replace('_', ' ').replaceFirstChar { it.uppercase() }
    val hybrid = lot?.let { store.get(it["C04"]) }?.get("name").orEmpty()
    val rows = listOf(
        "Date" to day(r["R03"]),
        "Lot" to lot?.get("C11").orEmpty(),
        "Crop" to listOf(crop, hybrid).filter { it.isNotBlank() }.joinToString(" · "),
        "Grower" to listOf(grower?.get("G01").orEmpty(), grower?.get("G02").orEmpty()).filter { it.isNotBlank() }.joinToString(", "),
        "Seed weight" to r["R01"] + " kg",
        "Moisture" to r["R02"] + "%",
        "Received at" to r["R06"],
        "Extraction" to r["R04"],
        "Handed over by" to listOf(r["R07"], r["R08"]).filter { it.isNotBlank() }.joinToString(" · "),
        "Received by" to r["by"],
    ).filter { it.second.isNotBlank() && it.second != " kg" && it.second != "%" }
    return ReceiptDoc(store.list(Kind.COMPANY).firstOrNull()?.get("name").orEmpty(), number, code, rows, Rules.receiptQr(number, code, link), r["R09"], r["R08"], r.synced,
        store.list(Kind.COMPANY).firstOrNull()?.get("logo").orEmpty())
}

/** The receipt as a one-page PDF, made on the phone. Kept in the app's cache and made again whenever it is shared. */
object ReceiptPdf {
    fun write(context: Context, doc: ReceiptDoc): File {
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(420, 595, 1).create())   // A5, in points
        val c = page.canvas
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 20f }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val mute = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF3F4A41.toInt() }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.4f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val fill = Paint().apply { style = Paint.Style.FILL }
        var y = 48f
        // The company's logo, fitted inside a 40 point square, with the name beside it.
        val mark = doc.logo.takeIf { it.isNotBlank() }?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
        if (mark != null) {
            val k = 40f / maxOf(mark.width, mark.height)
            c.drawBitmap(mark, null, RectF(32f, 24f, 32f + mark.width * k, 24f + mark.height * k), null)
            c.drawText(doc.company, 82f, 48f, text); y = 92f
        } else if (doc.company.isNotBlank()) { c.drawText(doc.company, 32f, y, text); y += 26f }
        c.drawText("Seed receipt", 32f, y, bold); y += 20f
        c.drawText(doc.number, 32f, y, text.apply { isFakeBoldText = true }); text.isFakeBoldText = false; y += 24f
        for ((k, v) in doc.rows) { c.drawText(k, 32f, y, mute); c.drawText(v.take(48), 130f, y, text); y += 18f }
        y += 14f
        c.drawText("Signature of " + doc.signedBy.ifBlank { "the person handing over" }, 32f, y, mute); y += 8f
        val w = 210f; val h = 70f
        c.drawRect(32f, y, 32f + w, y + h, ink.apply { color = 0xFFD9DED6.toInt() }); ink.color = 0xFF000000.toInt()
        for (s in Signature.parse(doc.signature)) for (n in 1 until s.size)
            c.drawLine(32f + s[n - 1].first * w / Signature.W, y + s[n - 1].second * h / Signature.H, 32f + s[n].first * w / Signature.W, y + s[n].second * h / Signature.H, ink)
        // The QR code, to the right of the signature.
        val m = Qr.matrix(doc.qr); val side = 110f; val cell = side / m.size; val qx = 420f - 32f - side; val qy = y - 20f
        for (row in m.indices) for (col in m[row].indices) if (m[row][col]) c.drawRect(qx + col * cell, qy + row * cell, qx + (col + 1) * cell + 0.2f, qy + (row + 1) * cell + 0.2f, fill)
        c.drawText("Check code " + doc.code, qx, qy + side + 14f, mute)
        y += h + 40f
        c.drawText("Scan the code to check this receipt.", 32f, y, mute); y += 13f
        c.drawText("Or give the number and check code to the company.", 32f, y, mute); y += 13f
        if (!doc.synced) c.drawText("Made on the phone. Not yet sent to the office.", 32f, y, mute)
        pdf.finishPage(page)
        val file = File(File(context.cacheDir, "receipts").apply { mkdirs() }, doc.number + ".pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    /** Opens the phone's share list (WhatsApp, email, print and so on) with the PDF attached. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share receipt").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A saved receipt: what it says, the signature, the QR code, and a button to share it as a PDF. */
@Composable
fun ReceiptViewScreen(store: Store, receiptId: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val r = remember { store.get(receiptId) } ?: return
    val doc = remember { receiptDoc(store, r) }
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    Page("Seed receipt", onBack = onBack, subtitle = doc.company.ifBlank { null }) {
        IconLine(AppIcons.Note, doc.number, Palette.Green, bold = true)
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { for ((k, v) in doc.rows) Text("$k: $v") }
        }
        if (doc.signature.isNotBlank()) { Text("Signature", fontWeight = FontWeight.SemiBold); SignatureView(doc.signature) }
        QrView(doc.qr)
        Hint("Scan to check this receipt.")
        Hint("Check code ${doc.code}")
        IconLine(if (doc.synced) AppIcons.Check else AppIcons.Clock, if (doc.synced) "Synced. The office has it." else "Waiting to sync.")
        ErrorLine(problem)
        ActionButton("Share receipt", AppIcons.Share, {
            runCatching { ReceiptPdf.share(context, ReceiptPdf.write(context, doc)) }.onFailure { problem = "Could not make the PDF." }
        })
        if (!r.synced) { ActionButton("Edit receipt", AppIcons.Edit, onEdit, primary = false); Hint("You can edit until it syncs.") }
    }
}
