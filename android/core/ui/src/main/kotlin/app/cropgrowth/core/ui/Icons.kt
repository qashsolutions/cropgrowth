package app.cropgrowth.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons drawn from SVG paths, matching the website's set. Always shown beside words. */
object AppIcons {
    private fun icon(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) b.addPath(
            pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }
    val User = icon("user", "M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8z", "M4 21c0-4 4-6 8-6s8 2 8 6")
    val List = icon("list", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01")
    val Leaf = icon("leaf", "M5 19c0-9 5-14 14-14 0 9-5 14-14 14z", "M5 19l7-7")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Check = icon("check", "M5 12l5 5 9-10")
    val Close = icon("x", "M6 6l12 12M18 6L6 18")
    val Mail = icon("mail", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M3 7l9 6 9-6")
    val Pin = icon("pin", "M12 21s7-6 7-11a7 7 0 1 0-14 0c0 5 7 11 7 11z", "M12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    val Clock = icon("clock", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 7v5l3 2")
    val Alert = icon("alert", "M12 4l9 16H3z", "M12 10v4M12 17h.01")
    val Flag = icon("flag", "M5 21V4M5 4h13l-3 4 3 4H5")
    val Camera = icon("cam", "M4 8h3l2-3h6l2 3h3v11H4z", "M12 10a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z")
    val Sync = icon("sync", "M4 12a8 8 0 0 1 14-5l2 2M20 12a8 8 0 0 1-14 5l-2-2", "M20 4v5h-5M4 20v-5h5")
    val Calendar = icon("cal", "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M3 10h18M8 3v4M16 3v4")
    val Back = icon("back", "M15 5l-7 7 7 7")
    val Next = icon("next", "M9 5l7 7-7 7")
    val Note = icon("note", "M6 3h9l4 4v14H6z", "M9 12h7M9 16h7M14 3v5h5")
    val Scale = icon("scale", "M12 4v16M6 20h12M5 8h14M5 8l-2 6h4zM19 8l-2 6h4z")
    val Flask = icon("flask", "M9 3h6M10 3v6l-5 9a2 2 0 0 0 2 3h10a2 2 0 0 0 2-3l-5-9V3", "M8 15h8")
    val Out = icon("out", "M10 4H5v16h5M14 8l4 4-4 4M18 12H9")
    val Help = icon("help", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 17h.01")
    val Share = icon("share", "M12 15V3M8 7l4-4 4 4M5 12v8h14v-8")
    val Edit = icon("edit", "M4 20h4L19 9l-4-4L4 16z", "M14 6l4 4")
    val Search = icon("search", "M11 5a6 6 0 1 0 0 12a6 6 0 1 0 0-12z", "M20 20l-4.5-4.5")
    val Filter = icon("filter", "M4 6h16M7 12h10M10 18h4")
    val Lock = icon("lock", "M6 11h12v10H6z", "M8 11V8a4 4 0 0 1 8 0v3")
}
