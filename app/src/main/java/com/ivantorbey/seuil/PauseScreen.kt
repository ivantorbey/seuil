package com.ivantorbey.seuil

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun SeuilTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}

private const val MIN_ANSWER_LENGTH = 3

/**
 * Écran de pause. La réponse à la question n'est ni enregistrée ni journalisée.
 *
 * @param nextExercise fournit un exercice, différent du précédent.
 */
@Composable
fun PauseScreen(
    header: String,
    question: String,
    nextExercise: () -> Exercise,
    onRenounce: () -> Unit,
    onEnter: () -> Unit,
) {
    var answered by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(24.dp)) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(header, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                QuestionStep(question, answered) { answered = true }
                if (answered) ExerciseStep(nextExercise) { done = true }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = onRenounce, modifier = Modifier.weight(1f)) { Text("Renoncer") }
                OutlinedButton(onClick = onEnter, enabled = answered && done, modifier = Modifier.weight(1f)) {
                    Text("Entrer")
                }
            }
        }
    }
}

@Composable
private fun QuestionStep(question: String, answered: Boolean, onAnswered: () -> Unit) {
    var answer by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val valid = answer.trim().length >= MIN_ANSWER_LENGTH
    val submit = {
        if (valid) {
            keyboard?.hide()
            onAnswered()
        }
    }

    Text(question, style = MaterialTheme.typography.headlineSmall)
    if (answered) {
        Text(answer.trim(), style = MaterialTheme.typography.bodyLarge)
        return
    }
    OutlinedTextField(
        value = answer,
        onValueChange = { answer = it },
        label = { Text("Ta réponse, en quelques mots") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        maxLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = submit, enabled = valid) { Text("Continuer") }
}

@Composable
private fun ExerciseStep(nextExercise: () -> Exercise, onDone: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    val exercise = remember(round) { nextExercise() }
    var result by remember(round) { mutableStateOf<Check?>(null) }
    val onResult = { check: Check ->
        result = check
        if (check == Check.RIGHT) onDone()
    }

    Text(exercise.type.title, style = MaterialTheme.typography.titleLarge)
    key(round) {
        when (exercise) {
            is NumberExercise -> {
                Text(exercise.prompt, style = MaterialTheme.typography.headlineMedium)
                AnswerField(result, KeyboardType.Number, if (exercise.type == ExerciseType.SEQUENCE) "Nombre suivant" else "Résultat") {
                    onResult(exercise.check(it))
                }
            }
            is MemoryExercise -> MemoryStep(exercise, result, onResult)
            is AnagramExercise -> {
                Text(exercise.letters.toList().joinToString(" "), style = MaterialTheme.typography.headlineMedium)
                AnswerField(result, KeyboardType.Text, "Mot de ${exercise.letters.length} lettres") {
                    onResult(exercise.check(it))
                }
            }
            is TrueFalseExercise -> {
                Text(exercise.fact.statement, style = MaterialTheme.typography.titleLarge)
                if (result == null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { onResult(exercise.check(true)) }) { Text("Vrai") }
                    OutlinedButton(onClick = { onResult(exercise.check(false)) }) { Text("Faux") }
                }
            }
            is TimedExercise -> TimedStep(exercise, result) { onResult(Check.RIGHT) }
        }
    }

    when (result) {
        null -> Unit
        Check.OTHER_WORD -> Text("Les lettres sont bonnes, mais je cherche un autre mot.")
        Check.RIGHT -> if (exercise !is TimedExercise) {
            Text("Exact." + explanation(exercise), style = MaterialTheme.typography.bodyLarge)
        }
        Check.WRONG -> {
            Text("Réponse : ${solution(exercise)}." + explanation(exercise), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = { round++ }) { Text("Nouvel exercice") }
        }
    }
}

private fun solution(exercise: Exercise): String = when (exercise) {
    is NumberExercise -> "${exercise.answer}"
    is MemoryExercise -> exercise.digits
    is AnagramExercise -> exercise.word
    is TrueFalseExercise -> if (exercise.fact.isTrue) "vrai" else "faux"
    is TimedExercise -> ""
}

private fun explanation(exercise: Exercise) =
    if (exercise is TrueFalseExercise) " ${exercise.fact.explanation}" else ""

@Composable
private fun AnswerField(result: Check?, type: KeyboardType, label: String, onSubmit: (String) -> Unit) {
    if (result == Check.RIGHT || result == Check.WRONG) return
    var input by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        if (input.isNotBlank()) {
            keyboard?.hide()
            onSubmit(input)
        }
    }
    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        label = { Text(label) },
        singleLine = true,
        // Sans correction : le clavier suggérerait le mot de l'anagramme.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = submit, enabled = input.isNotBlank()) { Text("Vérifier") }
}

@Composable
private fun MemoryStep(exercise: MemoryExercise, result: Check?, onResult: (Check) -> Unit) {
    var started by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    when {
        !started -> {
            Text("Retiens ${exercise.digits.length} chiffres affichés pendant ${exercise.seconds} secondes, puis retape-les.")
            Button(onClick = { started = true }) { Text("Commencer") }
        }
        !hidden -> {
            Text(exercise.digits.toList().joinToString(" "), style = MaterialTheme.typography.displaySmall)
            Countdown(exercise.seconds) { hidden = true }
        }
        else -> AnswerField(result, KeyboardType.Number, "Les ${exercise.digits.length} chiffres") { onResult(exercise.check(it)) }
    }
}

@Composable
private fun TimedStep(exercise: TimedExercise, result: Check?, onFinished: () -> Unit) {
    var started by remember { mutableStateOf(false) }
    Text(exercise.instruction, style = MaterialTheme.typography.bodyLarge)
    when {
        result != null -> Text("C'est fait.")
        started -> Countdown(exercise.seconds, onFinished)
        else -> Button(onClick = { started = true }) { Text("Commencer (${exercise.seconds} s)") }
    }
}

@Composable
private fun Countdown(seconds: Int, onFinished: () -> Unit) {
    var left by remember { mutableIntStateOf(seconds) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1_000)
            left--
        }
        onFinished()
    }
    LinearProgressIndicator(progress = { left / seconds.toFloat() }, modifier = Modifier.fillMaxWidth())
    Text("$left s")
}
