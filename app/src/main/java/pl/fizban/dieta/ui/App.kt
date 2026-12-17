package pl.fizban.dieta.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import pl.fizban.dieta.data.Store

/** Day currently shown/edited, shared by all tabs. */
object Ui {
    var day by mutableLongStateOf(Store.today())
}

enum class Tab(val label: String, val icon: String, val inNav: Boolean = true) {
    ASSISTANT("Asystent", "💬"),
    TODAY("Dzień", "☀"),
    PANTRY("Lodówka", "🧊"),
    SHOP("Zakupy", "🛒"),
    HISTORY("Historia", "📈"),
    ADD("Dodaj", "＋", inNav = false),
}

@Composable
fun App() {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Bg,
            background = Bg,
            surface = CardBg,
            onSurface = TextMain,
            onBackground = TextMain,
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            var tab by remember { mutableStateOf(Tab.ASSISTANT) }
            var settingsOpen by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        Tab.ASSISTANT -> AssistantScreen(onOpenSettings = { settingsOpen = true })
                        Tab.PANTRY -> PantryScreen()
                        Tab.TODAY -> TodayScreen(onAdd = { tab = Tab.ADD })
                        Tab.ADD -> AddScreen(onDone = { tab = Tab.TODAY })
                        Tab.SHOP -> ShoppingScreen()
                        Tab.HISTORY -> HistoryScreen(onOpenDay = { d ->
                            Ui.day = d
                            tab = Tab.TODAY
                        })
                    }
                }
                if (settingsOpen) SettingsDialog { settingsOpen = false }
                NavigationBar(containerColor = CardBg) {
                    for (t in Tab.entries.filter { it.inNav }) {
                        NavigationBarItem(
                            selected = tab == t || (tab == Tab.ADD && t == Tab.TODAY),
                            onClick = { tab = t },
                            icon = { Text(t.icon, fontSize = 20.sp) },
                            label = { Text(t.label, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = CardBg2)
                        )
                    }
                }
            }
        }
    }
}
