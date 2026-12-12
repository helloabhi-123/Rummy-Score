package com.rummyscore.app.online

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rummyscore.app.R

internal val playerPictures = linkedMapOf("logo" to "RummyScore logo", "king" to "King", "queen" to "Queen", "initials" to "Initials")

@Composable internal fun PlayerPicture(name: String, avatar: String, modifier: Modifier = Modifier) {
    val resource = when (avatar) {
        "king" -> R.drawable.playing_s_13
        "queen" -> R.drawable.playing_h_12
        "initials" -> null
        else -> R.drawable.rummyscore_king
    }
    Box(modifier.clip(CircleShape).background(Color(0xFF173E2A)), contentAlignment = Alignment.Center) {
        if (resource != null) Image(painterResource(resource), "$name player picture", Modifier.fillMaxSize(),
            contentScale = if (avatar == "logo") ContentScale.Fit else ContentScale.Crop)
        else Text(name.take(1).uppercase(), color = Color(0xFFFFD274))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PlayerProfileDialog(state: OnlineState, onDismiss: () -> Unit,
    onSave: (String, String, () -> Unit) -> Unit) {
    var name by rememberSaveable { mutableStateOf(state.name) }
    var avatar by rememberSaveable { mutableStateOf(state.avatar) }
    val valid = name.trim().length in 1..24 && name.none { it.code < 32 || it.code == 127 }
    AlertDialog(onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text("Edit player profile") },
        text = {
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerPicture(name.ifBlank { "Player" }, avatar, Modifier.size(48.dp))
                    Text("Your name and picture are visible to players in your rooms.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(name, { name = it.take(24) }, label = { Text("Player name") },
                    singleLine = true, enabled = !state.busy, isError = !valid, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    playerPictures.forEach { (id, label) ->
                        FilterChip(selected = avatar == id, onClick = { avatar = id }, enabled = !state.busy,
                            label = { Text(label) }, leadingIcon = { PlayerPicture(label, id, Modifier.size(24.dp)) })
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ onSave(name, avatar, onDismiss) }, enabled = valid && !state.busy && state.pendingAction == null) {
            Text(if (state.busy) "Saving…" else "Save profile")
        } },
        dismissButton = { TextButton(onDismiss, enabled = !state.busy) { Text("Cancel") } })
}
