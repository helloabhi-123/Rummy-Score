package com.rummyscore.app.ui.feature

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.rummyscore.app.RummyScoreViewModel
import com.rummyscore.app.ui.components.ConfirmationDialog

@Composable
internal fun ImportGameButton(model: RummyScoreViewModel, busy: Boolean) {
    val resolver = LocalContext.current.contentResolver
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> source = uri?.toString() }
    OutlinedButton({ picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy) {
        Text("Import game backup")
    }
    source?.let { path ->
        ConfirmationDialog("Import saved game?", "The imported game will have its own history entry.",
            "Import copy", { source = null }) {
            source = null
            model.importGame(resolver, Uri.parse(path))
        }
    }
}
