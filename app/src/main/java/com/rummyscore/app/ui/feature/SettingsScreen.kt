package com.rummyscore.app.ui.feature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import com.rummyscore.app.R
import com.rummyscore.app.BuildConfig
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rummyscore.app.ui.components.*
import com.rummyscore.domain.ThemeMode
import com.rummyscore.domain.GameFormat
import com.rummyscore.domain.GamePreferences

@Composable fun SettingsScreen(mode: ThemeMode, busy: Boolean, onTheme: (ThemeMode) -> Unit, onClear: () -> Unit, defaults: GamePreferences = GamePreferences(), onDefaults: (GamePreferences) -> Unit = {}, backup: @Composable () -> Unit = {}) {
    var clear by remember { mutableStateOf(false) }
    ScreenColumn {
        PageTitle("Make it your table.", "A comfortable view for every game night.")
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("Appearance")
            ThemeMode.entries.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(when (item) { ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto; ThemeMode.DARK -> Icons.Outlined.DarkMode; ThemeMode.LIGHT -> Icons.Outlined.LightMode }, null)
                    Spacer(Modifier.width(14.dp))
                    Text(when (item) { ThemeMode.SYSTEM -> "Use device theme"; ThemeMode.DARK -> "Dark green"; ThemeMode.LIGHT -> "Light" }, Modifier.weight(1f))
                    RadioButton(mode == item, { onTheme(item) }, enabled = !busy)
                }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("New game defaults")
            Text("Players: ${defaults.playerCount}")
            Row {
                TextButton({ onDefaults(defaults.copy(playerCount = defaults.playerCount - 1)) },
                    enabled = !busy && defaults.playerCount > 2) { Text("Fewer players") }
                TextButton({ onDefaults(defaults.copy(playerCount = defaults.playerCount + 1)) },
                    enabled = !busy && defaults.playerCount < 6) { Text("More players") }
            }
            var formatMenu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton({ formatMenu = true }, enabled = !busy) { Text("Format: ${defaults.format.label}") }
                DropdownMenu(formatMenu, { formatMenu = false }) {
                    GameFormat.entries.forEach { format ->
                        DropdownMenuItem(text = { Text(format.label) }, onClick = {
                            formatMenu = false
                            onDefaults(defaults.copy(format = format))
                        })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sound after saving a round", Modifier.weight(1f))
                Switch(defaults.sound, { onDefaults(defaults.copy(sound = it)) }, enabled = !busy)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Haptics after saving a round", Modifier.weight(1f))
                Switch(defaults.haptics, { onDefaults(defaults.copy(haptics = it)) }, enabled = !busy)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("Your data")
            Text("Stored on this device", style = MaterialTheme.typography.titleMedium)
            Muted("Games are saved offline. Changing your theme never changes your scores.")
            backup()
            OutlinedButton({ clear = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Icon(Icons.Outlined.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text("Clear game history") }
        }
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("About")
            Text("RummyScore", style = MaterialTheme.typography.headlineMedium)
            Image(painterResource(R.drawable.rummyscore_about_transparent), "Illustrated RummyScore branding with sample scores",
                Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit)
            Muted("Play Smart. Track Every Point.")
            Text("Created by Abhishek Vishwakarma", style = MaterialTheme.typography.titleSmall)
            Muted("Version ${BuildConfig.VERSION_NAME}")
            Muted("An offline Rummy scoreboard for 2–6 players. Track rounds, totals and game history, and export or restore your games. Your scores stay on your device unless you choose to share or export them.")
        }
    }
    if (clear) ConfirmationDialog("Clear all game history?", "All completed and unfinished games will be permanently deleted. Your theme preference will stay unchanged.", "Clear history", { clear = false }) { clear = false; onClear() }
}
