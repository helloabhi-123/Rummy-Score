package com.rummyscore.app.ui.feature

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.rummyscore.app.RummyScoreViewModel
import com.rummyscore.app.ui.components.ConfirmationDialog
import com.rummyscore.domain.Game

@Composable
internal fun ExportGameButton(model: RummyScoreViewModel, game: Game, busy: Boolean) {
    val resolver = LocalContext.current.contentResolver
    var confirm by remember { mutableStateOf(false) }
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = pendingId
        pendingId = null
        if (uri != null && id != null) model.exportGame(resolver, uri, id)
    }
    IconButton({ confirm = true }, enabled = !busy && pendingId == null) {
        Icon(Icons.Outlined.SaveAlt, "Export game backup")
    }
    if (confirm) ConfirmationDialog(
        "Export this game?",
        "The backup includes player names and scores. Choose a location you trust. Restore it later from Settings → Import game backup.",
        "Choose location", { confirm = false }
    ) {
        confirm = false
        pendingId = game.id
        picker.launch("RummyScore-${game.id}.json")
    }
}
