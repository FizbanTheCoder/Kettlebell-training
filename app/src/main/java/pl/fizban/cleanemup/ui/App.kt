package pl.fizban.cleanemup.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import pl.fizban.cleanemup.data.SessionId
import pl.fizban.cleanemup.data.Store
import pl.fizban.cleanemup.engine.SessionEngine

/** The running session lives outside composition so it survives navigation. */
object Active {
    var engine by mutableStateOf<SessionEngine?>(null)
        private set
    var id by mutableStateOf<SessionId?>(null)
        private set
    var kg by mutableStateOf(0)
        private set
    /** Clock shared by all screens; updated every 100 ms while a session is active. */
    var now by mutableLongStateOf(SystemClock.elapsedRealtime())

    fun begin(sessionId: SessionId) {
        val spec = pl.fizban.cleanemup.data.Program.week(sessionId.week)
        val s = Store.settings
        id = sessionId
        kg = s.kgPerBell
        engine = SessionEngine(
            totalSets = spec.sets,
            restRatio = spec.restRatio,
            prepMs = s.prepSec * 1000L,
            autoStart = s.autoStart,
        )
    }

    fun clear() {
        engine = null
        id = null
    }
}

enum class Screen { HOME, SESSION, HISTORY }

@Composable
fun App() {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Orange,
            onPrimary = Bg,
            background = Bg,
            surface = CardBg,
            onSurface = TextMain,
            onBackground = TextMain,
        )
    ) {
        val ctx = LocalContext.current
        val view = LocalView.current
        val engine = Active.engine
        DisposableEffect(engine) {
            view.keepScreenOn = engine != null
            onDispose { view.keepScreenOn = false }
        }
        LaunchedEffect(engine) {
            if (engine == null) return@LaunchedEffect
            while (true) {
                val t = SystemClock.elapsedRealtime()
                Feedback.play(ctx, engine.tick(t))
                Active.now = t
                delay(100)
            }
        }
        Surface(Modifier.fillMaxSize(), color = Bg) {
            var screen by remember { mutableStateOf(if (Active.engine != null) Screen.SESSION else Screen.HOME) }
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        onStart = { id ->
                            Active.begin(id)
                            screen = Screen.SESSION
                        },
                        onResume = { screen = Screen.SESSION },
                        onHistory = { screen = Screen.HISTORY },
                    )
                    Screen.SESSION -> SessionScreen(onExit = { screen = Screen.HOME })
                    Screen.HISTORY -> HistoryScreen(onBack = { screen = Screen.HOME })
                }
            }
        }
    }
}
