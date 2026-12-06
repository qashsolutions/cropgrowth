package app.cropgrowth.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A screen: one headline, an optional back link, scrolling content, an optional bar at the bottom. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    subtitle: String? = null,
    bottomBar: @Composable () -> Unit = {},
    top: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(containerColor = Palette.Bg, bottomBar = bottomBar) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            top()
            if (onBack != null) TextButton(onClick = onBack) { Icon(AppIcons.Back, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(backLabel) }
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) IconLine(AppIcons.User, subtitle)
            content()
            Spacer(Modifier.size(8.dp))
        }
    }
}

@Composable
fun ActionButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = true) {
    val body: @Composable RowScope.() -> Unit = { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(text, fontWeight = FontWeight.SemiBold) }
    val shape = RoundedCornerShape(12.dp)
    if (primary) Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled, shape = shape, content = body)
    else OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled, shape = shape, content = body)
}

@Composable
fun IconLine(icon: ImageVector, text: String, color: Color = Palette.Mut, bold: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Hint(text: String) = Text(text, color = Palette.Mut, style = MaterialTheme.typography.bodySmall)

@Composable
fun SectionTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = Palette.Green)
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, Palette.Line),
    ) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
}

/** A list row: bold title, up to two icon lines, and an optional status on the right. */
@Composable
fun RowCard(title: String, line1: Pair<ImageVector, String>? = null, line2: Pair<ImageVector, String>? = null, status: String? = null, warn: Boolean = false, onClick: (() -> Unit)? = null) {
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status != null) Text(status, color = if (warn) Palette.Warn else Palette.Mut, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
        line1?.let { IconLine(it.first, it.second) }
        line2?.let { IconLine(it.first, it.second) }
    }
}

@Composable
fun ErrorLine(text: String?) { if (!text.isNullOrBlank()) IconLine(AppIcons.Alert, text, Palette.Warn, bold = true) }

/**
 * The company's logo and name at the top of a screen. The space is fixed: a 72 dp square for the logo
 * (the picture is fitted inside it, never cropped or stretched) and up to two lines for the name.
 */
@Composable
fun BrandHeader(name: String, logo: java.io.File?) {
    val picture = remember(logo?.path, logo?.lastModified()) { logo?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() } }
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picture != null) Image(picture, "$name logo", Modifier.size(72.dp), contentScale = ContentScale.Fit)
        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
