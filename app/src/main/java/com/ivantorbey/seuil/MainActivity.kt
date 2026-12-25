package com.ivantorbey.seuil

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { HomeScreen() }
            }
        }
    }
}

@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(isServiceEnabled(context)) }
    // L'état peut avoir changé pendant un passage dans les réglages système.
    var lines by remember { mutableStateOf(Journal.lastLines(context, JOURNAL_LINES)) }
    val usage = remember { WhatsAppUsage(context) }
    val stats = remember { DayStats(context) }
    var usageAllowed by remember { mutableStateOf(usage.allowed) }
    var openings by remember { mutableStateOf(stats.openings) }
    var minutes by remember { mutableStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        usageAllowed = usage.allowed
        openings = stats.openings
        minutes = if (usageAllowed) usage.todayMs() / 60_000 else 0L
        enabled = isServiceEnabled(context)
        lines = Journal.lastLines(context, JOURNAL_LINES)
    }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Seuil", style = MaterialTheme.typography.headlineLarge)
        if (!enabled) {
            Text("Le service est inactif. Dans les réglages d'accessibilité, choisis Seuil et active-le.")
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text("Réglages d'accessibilité")
            }
        }
        if (usageAllowed) {
            Text("WhatsApp aujourd'hui", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ouvert $openings fois · $minutes min passées",
                style = MaterialTheme.typography.headlineSmall,
            )
        } else {
            Text("Pour compter les ouvertures et le temps passé, autorise Seuil dans l'accès aux données d'utilisation.")
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) {
                Text("Accès aux données d'utilisation")
            }
        }
        Text("Journal", style = MaterialTheme.typography.titleMedium)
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
    return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty()
        .split(':')
        .any { ComponentName.unflattenFromString(it) == target }
}
