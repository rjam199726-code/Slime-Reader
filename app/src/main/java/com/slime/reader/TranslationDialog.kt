package com.slime.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

private data class TranslationLanguage(val name: String, val code: String)

private val slimeTranslationLanguages = listOf(
    TranslationLanguage("English", TranslateLanguage.ENGLISH),
    TranslationLanguage("Japanese", TranslateLanguage.JAPANESE),
    TranslationLanguage("Korean", TranslateLanguage.KOREAN),
    TranslationLanguage("Chinese (Simplified)", TranslateLanguage.CHINESE),
    TranslationLanguage("Spanish", TranslateLanguage.SPANISH),
    TranslationLanguage("French", TranslateLanguage.FRENCH),
    TranslationLanguage("German", TranslateLanguage.GERMAN),
    TranslationLanguage("Italian", TranslateLanguage.ITALIAN),
    TranslationLanguage("Portuguese", TranslateLanguage.PORTUGUESE),
    TranslationLanguage("Russian", TranslateLanguage.RUSSIAN),
    TranslationLanguage("Arabic", TranslateLanguage.ARABIC),
    TranslationLanguage("Hindi", TranslateLanguage.HINDI)
)

private fun languageName(code: String): String =
    slimeTranslationLanguages.firstOrNull { it.code == code }?.name ?: code

@Composable
fun TranslationDialog(
    selectedText: String,
    onDismiss: () -> Unit,
    initialTargetLanguage: String = "English",
    onTranslationResult: ((String) -> Unit)? = null
) {
    var target by remember(selectedText, initialTargetLanguage) { mutableStateOf(slimeTranslationLanguages.firstOrNull { it.name.equals(initialTargetLanguage, ignoreCase = true) || (initialTargetLanguage.equals("Mandarin", true) && it.code == TranslateLanguage.CHINESE) } ?: slimeTranslationLanguages.first()) }
    var detectedSource by remember(selectedText) { mutableStateOf<String?>(null) }
    var translatedText by remember(selectedText) { mutableStateOf("") }
    var status by remember(selectedText) { mutableStateOf("Choose a target language, then tap Translate.") }
    var translating by remember(selectedText) { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Translate selection", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Selected text", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(selectedText)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("To:", modifier = Modifier.width(36.dp), fontWeight = FontWeight.Medium)
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { languageMenu = true }, enabled = !translating) {
                            Text(target.name)
                        }
                        DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                            slimeTranslationLanguages.forEach { language ->
                                DropdownMenuItem(
                                    text = { Text(language.name) },
                                    onClick = {
                                        target = language
                                        translatedText = ""
                                        status = "Ready to translate."
                                        languageMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (translating) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text(status)
                    }
                } else {
                    Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (translatedText.isNotBlank()) {
                    Text("Translation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(translatedText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !translating && selectedText.isNotBlank(),
                onClick = {
                    translating = true
                    translatedText = ""
                    detectedSource = null
                    status = "Detecting language…"
                    val identifier = LanguageIdentification.getClient()
                    identifier.identifyLanguage(selectedText)
                        .addOnSuccessListener { sourceCode ->
                            identifier.close()
                            if (sourceCode == "und") {
                                translating = false
                                status = "Couldn't identify the selected text's language. Try selecting a longer passage."
                            } else {
                                detectedSource = sourceCode
                                if (sourceCode == target.code) {
                                    translatedText = selectedText
                                    onTranslationResult?.invoke(selectedText)
                                    translating = false
                                    status = "The selected text is already in ${target.name}."
                                } else if (sourceCode !in slimeTranslationLanguages.map { it.code }) {
                                    translating = false
                                    status = "The detected language (${languageName(sourceCode)}) isn't supported for on-device translation yet."
                                } else {
                                    status = "Preparing ${languageName(sourceCode)} → ${target.name} model…"
                                    val translator = Translation.getClient(
                                        TranslatorOptions.Builder()
                                            .setSourceLanguage(sourceCode)
                                            .setTargetLanguage(target.code)
                                            .build()
                                    )
                                    translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
                                        .addOnSuccessListener {
                                            status = "Translating…"
                                            translator.translate(selectedText)
                                                .addOnSuccessListener { result ->
                                                    translatedText = result
                                                    onTranslationResult?.invoke(result)
                                                    translating = false
                                                    status = "${languageName(sourceCode)} → ${target.name}"
                                                    translator.close()
                                                }
                                                .addOnFailureListener { error ->
                                                    translating = false
                                                    status = "Translation failed: ${error.localizedMessage ?: "Please try again."}"
                                                    translator.close()
                                                }
                                        }
                                        .addOnFailureListener { error ->
                                            translating = false
                                            status = "Couldn't download the language model. Connect to the internet and try again. ${error.localizedMessage ?: ""}"
                                            translator.close()
                                        }
                                }
                            }
                        }
                        .addOnFailureListener { error ->
                            identifier.close()
                            translating = false
                            status = "Language detection failed: ${error.localizedMessage ?: "Please try again."}"
                        }
                }
            ) { Text("Translate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
