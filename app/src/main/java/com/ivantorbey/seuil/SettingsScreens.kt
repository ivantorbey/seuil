package com.ivantorbey.seuil

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun ScreenTitle(title: String, onBack: () -> Unit) {
    Column {
        TextButton(onClick = onBack) { Text("← Retour") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun SectionTitle(title: String) {
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onQuestions: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }

    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Réglages", onBack)

        SectionTitle("Délais")
        Stepper("Ne pas reproposer la pause si je reviens avant", settings.returnDelayMinutes, 0..30, 1, "min") {
            settings.returnDelayMinutes = it
        }
        Stepper("Pause si je reste dans WhatsApp après un appel", settings.afterCallSeconds, 5..60, 5, "s") {
            settings.afterCallSeconds = it
        }

        SectionTitle("Difficulté")
        var level by remember { mutableIntStateOf(settings.level) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Facile", "Moyen", "Difficile").forEachIndexed { index, name ->
                FilterChip(
                    selected = level == index + 1,
                    onClick = {
                        level = index + 1
                        settings.level = level
                    },
                    label = { Text(name) },
                )
            }
        }

        SectionTitle("Exercices")
        var enabled by remember { mutableStateOf(settings.enabledTypes) }
        ExerciseType.entries.forEach { type ->
            val active = type in enabled
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(type.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = active,
                    // Il en faut toujours au moins un.
                    enabled = !active || enabled.size > 1,
                    onCheckedChange = {
                        settings.setEnabled(type, it)
                        enabled = settings.enabledTypes
                    },
                    modifier = Modifier.semantics { contentDescription = type.title },
                )
            }
            if (active && type.defaultSeconds > 0) {
                val memory = type == ExerciseType.MEMORY
                Stepper(
                    label = if (memory) "Durée d'affichage" else "Durée",
                    initial = settings.seconds(type),
                    range = if (memory) 2..15 else 5..120,
                    step = if (memory) 1 else 5,
                    unit = "s",
                ) { settings.setSeconds(type, it) }
            }
        }

        SectionTitle("Questions")
        OutlinedButton(onClick = onQuestions) { Text("Modifier les questions") }

        ContentFileSection()
    }
}

@Composable
private fun Stepper(label: String, initial: Int, range: IntRange, step: Int, unit: String, onChange: (Int) -> Unit) {
    var value by remember { mutableIntStateOf(initial) }
    fun change(next: Int) {
        value = next.coerceIn(range)
        onChange(value)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(
            onClick = { change(value - step) },
            enabled = value > range.first,
            modifier = Modifier.semantics { contentDescription = "Diminuer : $label" },
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text("$value $unit", style = MaterialTheme.typography.bodyLarge)
        TextButton(
            onClick = { change(value + step) },
            enabled = value < range.last,
            modifier = Modifier.semantics { contentDescription = "Augmenter : $label" },
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

/** Mots et vrai/faux : trop nombreux pour être modifiés un par un ici, ils passent par le fichier JSON. */
@Composable
private fun ContentFileSection() {
    val context = LocalContext.current
    var content by remember { mutableStateOf(ContentStore.load(context)) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("fichier inaccessible")
            output.bufferedWriter().use { it.write(ContentStore.export(context)) }
        }.fold({ "Fichier exporté." }, { "Export impossible : ${it.message}" })
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) message = runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: error("fichier inaccessible")
            ContentStore.import(context, input.bufferedReader().use { it.readText() })
        }.fold(
            onSuccess = {
                content = it
                "Fichier importé."
            },
            onFailure = { "Rien n'a été modifié. ${it.message}" },
        )
    }

    SectionTitle("Mots et vrai/faux")
    Text("${content.words.size} mots et ${content.facts.size} vrai/faux. Exporte le fichier JSON, modifie-le, puis importe-le.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { exporter.launch("seuil-contenu.json") }) { Text("Exporter") }
        // Certains gestionnaires de fichiers ne reconnaissent pas le type JSON.
        OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("Importer") }
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    TextButton(onClick = { confirmRestore = true }) { Text("Rétablir le contenu d'origine") }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Rétablir le contenu d'origine ?") },
            text = { Text("Tes questions, mots et vrai/faux modifiés seront perdus.") },
            confirmButton = {
                TextButton(onClick = {
                    ContentStore.restoreAll(context)
                    content = ContentStore.load(context)
                    message = "Contenu d'origine rétabli."
                    confirmRestore = false
                }) { Text("Rétablir") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Annuler") } },
        )
    }
}

@Composable
fun QuestionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var questions by remember { mutableStateOf(ContentStore.load(context).questions) }
    // Index de la question ouverte ; questions.size pour une nouvelle.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    fun save(updated: List<String>) {
        ContentStore.saveQuestions(context, updated)
        questions = updated
        editing = null
    }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Questions", onBack)
        Text("Touche une question pour la modifier ou la supprimer.")
        Button(onClick = { editing = questions.size }) { Text("Ajouter une question") }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(questions) { index, question ->
                Text(
                    question,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable { editing = index }.padding(vertical = 14.dp),
                )
                HorizontalDivider()
            }
        }
    }

    editing?.let { index ->
        val existing = questions.getOrNull(index)
        var text by rememberSaveable(index) { mutableStateOf(existing.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (existing == null) "Nouvelle question" else "Modifier la question") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        val value = text.trim()
                        save(if (existing == null) questions + value else questions.mapIndexed { i, q -> if (i == index) value else q })
                    },
                ) { Text("Enregistrer") }
            },
            dismissButton = {
                Row {
                    if (existing != null && questions.size > 1) {
                        TextButton(onClick = { save(questions.filterIndexed { i, _ -> i != index }) }) { Text("Supprimer") }
                    }
                    TextButton(onClick = { editing = null }) { Text("Annuler") }
                }
            },
        )
    }
}
