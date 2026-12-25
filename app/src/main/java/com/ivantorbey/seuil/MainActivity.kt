package com.ivantorbey.seuil

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.provider.Settings as SystemSettings

private enum class Screen { HOME, SETTINGS, QUESTIONS, JOURNAL }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SeuilTheme {
                Surface(Modifier.fillMaxSize()) {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                    val back = { screen = if (screen == Screen.QUESTIONS) Screen.SETTINGS else Screen.HOME }
                    BackHandler(enabled = screen != Screen.HOME) { back() }
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            onSettings = { screen = Screen.SETTINGS },
                            onJournal = { screen = Screen.JOURNAL },
                        )
                        Screen.SETTINGS -> SettingsScreen(onBack = back, onQuestions = { screen = Screen.QUESTIONS })
                        Screen.QUESTIONS -> QuestionsScreen(onBack = back)
                        Screen.JOURNAL -> JournalScreen(onBack = back)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(onSettings: () -> Unit, onJournal: () -> Unit) {
    val context = LocalContext.current
    val usage = remember { WhatsAppUsage(context) }
    val stats = remember { DayStats(context) }
    var enabled by remember { mutableStateOf(isServiceEnabled(context)) }
    var usageAllowed by remember { mutableStateOf(usage.allowed) }
    var seesCalls by remember { mutableStateOf(canSeeCalls(context)) }
    var openings by remember { mutableStateOf(stats.openings) }
    var renunciations by remember { mutableStateOf(stats.renunciations) }
    var minutes by remember { mutableStateOf(0L) }
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { seesCalls = it }
    // Tout peut avoir changé pendant un passage dans les réglages système ou dans WhatsApp.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        enabled = isServiceEnabled(context)
        usageAllowed = usage.allowed
        seesCalls = canSeeCalls(context)
        openings = stats.openings
        renunciations = stats.renunciations
        minutes = if (usageAllowed) usage.todayMs() / 60_000 else 0L
    }

    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Seuil", style = MaterialTheme.typography.headlineLarge)
        if (!enabled) {
            Text("Le service est inactif. Dans les réglages d'accessibilité, choisis Seuil et active-le.")
            Button(onClick = { context.startActivity(Intent(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text("Réglages d'accessibilité")
            }
        }
        if (usageAllowed) {
            Text("WhatsApp aujourd'hui", style = MaterialTheme.typography.titleMedium)
            Text("Ouvert $openings fois · $minutes min passées", style = MaterialTheme.typography.headlineSmall)
            Text("Dont $renunciations renoncements")
        } else {
            Text("Pour compter les ouvertures et le temps passé, autorise Seuil dans l'accès aux données d'utilisation.")
            Button(onClick = { context.startActivity(Intent(SystemSettings.ACTION_USAGE_ACCESS_SETTINGS)) }) {
                Text("Accès aux données d'utilisation")
            }
        }
        if (!seesCalls) {
            Text("Pour que la pause ne cache pas un appel qui sonne, autorise l'accès au téléphone. Seuil ne lit ni les numéros ni l'historique.")
            Button(onClick = { askPhone.launch(Manifest.permission.READ_PHONE_STATE) }) { Text("Détecter les appels") }
        }
        OutlinedButton(onClick = onSettings) { Text("Réglages") }
        TextButton(onClick = onJournal) { Text("Journal technique") }
    }
}

@Composable
private fun JournalScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf(Journal.lastLines(context, JOURNAL_LINES)) }
    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Journal technique", onBack)
        Row {
            TextButton(onClick = { lines = Journal.lastLines(context, JOURNAL_LINES) }) { Text("Actualiser") }
            TextButton(onClick = {
                Journal.clear(context)
                lines = emptyList()
            }) { Text("Effacer") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private const val JOURNAL_LINES = 200

private fun isServiceEnabled(context: Context): Boolean {
    val target = ComponentName(context, PauseService::class.java)
    return SystemSettings.Secure
        .getString(context.contentResolver, SystemSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty()
        .split(':')
        .any { ComponentName.unflattenFromString(it) == target }
}
