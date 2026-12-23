package de.theo687.deck.ui.common

import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.theo687.deck.ui.theme.DeckTheme

/**
 * Um so viel rückt die Leiste in den unteren Systemabstand hinein. Unter den Reitern sind 16 dp frei;
 * iOS hält für den Home-Balken 34 pt frei, ohne Überlappung wird der Rand zu hoch.
 */
internal expect val tabBarInsetOverlap: Dp

data class TabItem(val label: String, val icon: DrawableResource, val fill: DrawableResource, val badge: Int = 0)

/**
 * Hauptmenü als Karteireiter: Der aktive Reiter hängt am Blatt darüber (mit eingezogenen Ecken)
 * und gleitet beim Wechsel mit. Drei Einträge, Einstellungen liegen hinter dem Konto oben rechts.
 */
@Composable
fun TabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit) {
    val c = DeckTheme.colors
    val bg = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxWidth().background(c.head)
        .windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets(bottom = tabBarInsetOverlap))).height(82.dp).padding(horizontal = 36.dp)) {
        val colW = maxWidth / items.size
        val x by animateDpAsState(colW * selected, tween(280, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)), label = "tab")
        Box(
            Modifier.offset(x = x, y = (-1).dp).width(colW).height(67.dp).drawBehind {
                val r = 14.dp.toPx()
                val rr = 20.dp.toPx()
                val w = size.width
                val h = size.height
                // Reiter mit abgerundeten unteren Ecken
                val tab = Path().apply {
                    moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - rr)
                    arcTo(Rect(w - 2 * rr, h - 2 * rr, w, h), 0f, 90f, false)
                    lineTo(rr, h)
                    arcTo(Rect(0f, h - 2 * rr, 2 * rr, h), 90f, 90f, false)
                    close()
                }
                drawPath(tab, bg)
                // Eingezogene Ecken links und rechts, wo der Reiter ans Blatt anschließt
                val left = Path().apply {
                    moveTo(-r, 0f); lineTo(0f, 0f); lineTo(0f, r)
                    arcTo(Rect(-2 * r, 0f, 0f, 2 * r), 0f, -90f, false)
                    close()
                }
                val right = Path().apply {
                    moveTo(w, 0f); lineTo(w + r, 0f)
                    arcTo(Rect(w, 0f, w + 2 * r, 2 * r), -90f, -90f, false)
                    close()
                }
                drawPath(left, bg)
                drawPath(right, bg)
            },
        )
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, t ->
                val on = i == selected
                val tint = if (on) MaterialTheme.colorScheme.onBackground else lerp(c.head, c.headInk, 0.72f)
                Column(
                    Modifier.weight(1f).height(66.dp).clip(RoundedCornerShape(18.dp))
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .semantics { this.selected = on; contentDescription = t.label + if (t.badge > 0) ", ${t.badge} neu" else "" },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Box {
                        DeckIcon(t.fill, tint = tint.copy(alpha = if (on) 0.2f else 0f), size = 25.dp)
                        DeckIcon(t.icon, tint = tint, size = 25.dp)
                        if (t.badge > 0) Text(
                            t.badge.coerceAtMost(99).toString(),
                            color = if (on) bg else c.head, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp,
                            modifier = Modifier.align(Alignment.TopStart).offset(x = 15.dp, y = (-8).dp).height(19.dp).defaultMinSize(minWidth = 19.dp)
                                .clip(RoundedCornerShape(99.dp)).background(if (on) MaterialTheme.colorScheme.onBackground else c.headInk).padding(horizontal = 5.dp),
                        )
                    }
                    Text(t.label, color = tint, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
