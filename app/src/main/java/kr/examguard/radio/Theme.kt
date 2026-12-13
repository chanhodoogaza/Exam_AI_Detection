package kr.examguard.radio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object C {
    val Orange = Color(0xFFD97757)
    val OrangeDark = Color(0xFFB95A3A)
    val OrangeLight = Color(0xFFF6E3DA)
    val OrangeXL = Color(0xFFFBF1EC)
    val Cream = Color(0xFFFAF7F2)
    val Sand = Color(0xFFF1EAE0)
    val Ink = Color(0xFF1F1E1D)
    val Ink2 = Color(0xFF3D3935)
    val Muted = Color(0xFF7A726B)
    val Line = Color(0xFFE7DFD5)
    val Green = Color(0xFF4F8A5B)
    val GreenLight = Color(0xFFE5F0E6)
    val Amber = Color(0xFFD99A2B)
    val AmberLight = Color(0xFFFBF0DA)
    val Red = Color(0xFFD2543A)
    val RedLight = Color(0xFFF9E1DA)
    val Gray = Color(0xFFB8B0A7)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Orange, onPrimary = Color.White,
            secondary = C.Green, onSecondary = Color.White,
            background = Color.White, onBackground = C.Ink,
            surface = Color.White, onSurface = C.Ink,
            surfaceVariant = C.Cream, onSurfaceVariant = C.Ink2,
            outline = C.Line,
        ),
        content = content,
    )
}

fun levelColor(l: Level): Color = when (l) {
    Level.ALERT -> C.Red
    Level.CAUTION -> C.Amber
    Level.NONE -> C.Green
}

fun levelLight(l: Level): Color = when (l) {
    Level.ALERT -> C.RedLight
    Level.CAUTION -> C.AmberLight
    Level.NONE -> C.GreenLight
}

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = C.Cream, border: Color = C.Line, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = color, border = BorderStroke(1.dp, border)) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
fun Chip(text: String, bg: Color = C.OrangeLight, fg: Color = C.OrangeDark) {
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Kicker(text: String) {
    Text(text, color = C.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
}
