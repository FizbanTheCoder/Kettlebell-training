@file:OptIn(ExperimentalMaterial3Api::class)

package pl.fizban.kettlebell.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pl.fizban.kettlebell.data.DayPlan

private val tabs = listOf(
    "🏠" to "Dziś",
    "📅" to "Plan",
    "⏱️" to "Trening",
    "🥗" to "Dieta",
    "📓" to "Dziennik"
)

@Composable
fun App() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            Ticker.tick(ctx)
            delay(250)
        }
    }

    val startWorkout: (DayPlan) -> Unit = { plan ->
        val s = plan.session
        if (s != null && !Workout.active) {
            Workout.start(s, plan.date.toEpochDay(), plan.label)
        }
        tab = 2
    }

    KbTheme {
        if (settingsOpen) {
            BackHandler { settingsOpen = false }
            SettingsScreen(onBack = { settingsOpen = false })
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                if (tab == 0) "Kettlebell Plan" else tabs[tab].second,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        actions = {
                            TextButton(onClick = { settingsOpen = true }) { Text("⚙️ Ustawienia", color = Orange) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = Color(0xFF1A1A1A)) {
                        tabs.forEachIndexed { i, (icon, label) ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = {
                                    val badge = if (i == 2 && (Workout.active || Interval.active)) "🔴" else icon
                                    Text(badge, fontSize = 20.sp)
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = Orange,
                                    indicatorColor = Orange.copy(alpha = 0.25f)
                                )
                            )
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        0 -> TodayScreen(
                            onStart = startWorkout,
                            onOpenSettings = { settingsOpen = true },
                            onOpenDiet = { tab = 3 },
                            onOpenTimer = { tab = 2 }
                        )
                        1 -> CalendarScreen(onStart = startWorkout)
                        2 -> TimerScreen(onStart = startWorkout)
                        3 -> DietScreen()
                        else -> JournalScreen()
                    }
                }
            }
        }
    }
}
