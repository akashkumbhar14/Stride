package dev.stride.routine

import android.os.Bundle
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var openToday by mutableIntStateOf(0)
    private var openFocus by mutableIntStateOf(0)
    private var openBackup by mutableIntStateOf(0)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "dev.stride.routine.TODAY") openToday++
        if (intent.action == OPEN_FOCUS) openFocus++
    }
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val row = (application as Stride).db.currentSession()
            if (!hasWindowFocus() && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return@launch
            if (!FocusService.alive) {
                if (row != null && !row.paused) timerCommand(Action.RESTORE)
                else FocusRule(this@MainActivity).release()
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.action == OPEN_FOCUS) openFocus++
        val settings = getSharedPreferences("display", MODE_PRIVATE)
        setContent {
            var light by remember { mutableStateOf(settings.getBoolean("light", false)) }
            DisposableEffect(light) {
                val bars = if (light) SystemBarStyle.light(0, 0) else SystemBarStyle.dark(0)
                enableEdgeToEdge(bars, bars)
                onDispose { }
            }
            StrideTheme(light) {
                Home(light, openToday, openFocus, openBackup, { openBackup++ }, { openBackup = 0 }) {
                    light = !light
                    settings.edit().putBoolean("light", light).apply()
                }
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector, val subtitle: String) {
    Today("Today", Icons.Outlined.Checklist, ""),
    Plan("Plan", Icons.Outlined.CalendarMonth, "Your workday"),
    Focus("Focus", Icons.Outlined.Timer, "Study timer"),
    Reports("Reports", Icons.Outlined.BarChart, "Your progress")
}

@Composable
private fun Home(light: Boolean, openToday: Int, openFocus: Int, openBackup: Int, backup: () -> Unit, closeBackup: () -> Unit, toggle: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    val state = rememberSaveableStateHolder()
    LaunchedEffect(openFocus) {
        if (openFocus != 0) tab = Tab.Focus
    }
    LaunchedEffect(openToday) {
        if (openToday != 0) {
            tab = Tab.Today
        }
    }
    val date = currentDate()
    if (openBackup > 0) BackupDialog(closeBackup)
    val colors = MaterialTheme.colorScheme
    BackHandler(tab != Tab.Today) { tab = Tab.Today }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = item == tab, onClick = { tab = item },
                        icon = { Icon(item.icon, null) }, label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primary, selectedTextColor = colors.primary,
                            indicatorColor = colors.primary.copy(alpha = .12f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        state.SaveableStateProvider(tab.name) {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Caption(if (tab == Tab.Today) date.format(
                                DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
                            ) else tab.subtitle)
                            Text(tab.label, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = backup) {
                            Icon(Icons.Outlined.SaveAlt, "Backup and restore")
                        }
                        IconButton(onClick = toggle, colors = IconButtonDefaults.iconButtonColors(
                            containerColor = colors.surface, contentColor = colors.primary)) {
                            Icon(if (light) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                stringResource(if (light) R.string.dark_mode else R.string.light_mode))
                        }
                    }
                    when (tab) {
                        Tab.Today -> TodayScreen(date, openToday)
                        Tab.Plan -> {
                            PlannerTools(date)
                            PlanScreen(date.toEpochDay())
                        }
                        Tab.Focus -> FocusScreen(date.toEpochDay())
                        Tab.Reports -> {
                            WeeklyTargets(date)
                            ReportsScreen(date)
                        }
                    }
                }
            }
        }
    }
}
