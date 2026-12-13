package pl.fizban.cleanemup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.cleanemup.engine.Phase

val Bg = Color(0xFF121212)
val CardBg = Color(0xFF1E1E1E)
val CardBg2 = Color(0xFF2A2A2A)
val Orange = Color(0xFFFF7A1A)
val Green = Color(0xFF4CAF50)
val Muted = Color(0xFFA0A0A0)
val TextMain = Color(0xFFF2F2F2)

fun phaseColor(p: Phase, started: Boolean): Color = when (p) {
    Phase.READY -> if (started) Color(0xFF1F5A2A) else Color(0xFF1A1A1A)
    Phase.PREP -> Color(0xFF7A5200)
    Phase.WORK -> Color(0xFF8E2A0E)
    Phase.REST -> Color(0xFF0F3D63)
    Phase.DONE -> Color(0xFF1A1A1A)
}

@Composable
fun SectionCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (title != null) {
            Text(title.uppercase(), color = Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        content()
    }
}
