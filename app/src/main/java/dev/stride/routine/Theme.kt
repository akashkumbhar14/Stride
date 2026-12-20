package dev.stride.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = darkColorScheme(
    background = Color(0xFF151617), surface = Color(0xFF232527),
    onBackground = Color(0xFFF4F5F6), onSurface = Color(0xFFF4F5F6),
    primary = Color(0xFFFFB438), onPrimary = Color(0xFF251700),
    secondary = Color(0xFF52D88A), onSecondary = Color(0xFF082614),
    onSurfaceVariant = Color(0xFFB5B9BF), surfaceVariant = Color(0xFF373A3E),
    outlineVariant = Color(0xFF393C40)
)
private val Day = lightColorScheme(
    background = Color(0xFFF3F4F6), surface = Color.White,
    onBackground = Color(0xFF181B20), onSurface = Color(0xFF181B20),
    primary = Color(0xFF985500), onPrimary = Color.White,
    secondary = Color(0xFF087243), onSecondary = Color.White,
    onSurfaceVariant = Color(0xFF575F6A), surfaceVariant = Color(0xFFE8EBEF),
    outlineVariant = Color(0xFFE0E3E7)
)

@Composable
fun StrideTheme(light: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (light) Day else Night,
        shapes = Shapes(medium = RoundedCornerShape(15.dp)), content = content)
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content)
    }
}

@Composable
fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun Heading(text: String) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Options(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface, MaterialTheme.shapes.medium)
        .padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).heightIn(min = 48.dp)
                .background(if (active) colors.surfaceVariant else Color.Transparent, RoundedCornerShape(12.dp))
                .selectable(active, role = Role.RadioButton) { change(index) }.padding(4.dp),
                contentAlignment = Alignment.Center) {
                Text(label, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) colors.primary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Dial(fraction: Float, large: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.size(if (large) 180.dp else 92.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxSize(),
            strokeWidth = 7.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}
