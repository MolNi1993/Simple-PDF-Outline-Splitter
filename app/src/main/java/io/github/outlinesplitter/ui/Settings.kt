package io.github.outlinesplitter.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.outlinesplitter.AppLanguage
import io.github.outlinesplitter.R

// ================= Einstellungen =================

/** Einstellungen: Sprache der Oberfläche (Liste eingeklappt) und Zugang zu den Protokoll-Einstellungen. */
@Composable
internal fun SettingsDialog(onDismiss: () -> Unit, onLanguage: (String) -> Unit, onLogSettings: () -> Unit) {
    val context = LocalContext.current
    val current = AppLanguage.current(context)
    var open by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // ---- Sprache ----
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { open = !open }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.labelLarge)
                        Text(
                            AppLanguage.nativeNames[current] ?: current,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        if (open) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        stringResource(if (open) R.string.cd_collapse else R.string.cd_expand)
                    )
                }
                AnimatedVisibility(open) {
                    Column { LanguageOptions(current, onLanguage) }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                // ---- Debug-Protokoll ----
                Text(stringResource(R.string.log_title), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onLogSettings, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_log), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.menu_log_settings))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_close)) } }
    )
}

/** Die 11 Sprachen: Name in der Sprache selbst, darunter der Name in der aktuellen Oberflächensprache. */
@Composable
internal fun LanguageOptions(current: String, onPick: (String) -> Unit) {
    val ui = LocalConfiguration.current.locales[0]
    AppLanguage.codes.forEach { code ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(selected = code == current, onClick = { onPick(code) }, role = Role.RadioButton)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = code == current, onClick = null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    AppLanguage.nativeNames[code] ?: code,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (code == current) FontWeight.SemiBold else FontWeight.Normal
                )
                val local = AppLanguage.displayName(code, ui)
                if (code != current && local.isNotBlank() && local != AppLanguage.nativeNames[code]) {
                    Text(local, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ================= Sprachwahl beim ersten Start (GitHub-Ausführung) =================

@Composable
fun LanguageScreen(current: String, onPick: (String) -> Unit, onContinue: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_split), null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.app_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.welcome_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    LanguageOptions(current, onPick)
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.btn_continue))
            }
        }
    }
}
