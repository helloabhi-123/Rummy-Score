package com.rummyscore.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rummyscore.app.ui.theme.PlayerColors
import com.rummyscore.domain.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val historyDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy")

@Composable fun Eyebrow(text: String) { Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
@Composable fun Muted(text: String) { Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, style = MaterialTheme.typography.headlineLarge); Muted(subtitle) }
}
@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}
@Composable fun PrimaryButton(text: String, icon: ImageVector = Icons.Outlined.Add, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(16.dp)) {
        Icon(icon, null, Modifier.size(21.dp)); Spacer(Modifier.width(10.dp)); Text(text, Modifier.weight(1f), fontWeight = FontWeight.Bold)
    }
}
@Composable fun PlayerAvatar(player: Player, size: Int = 42) {
    val color = PlayerColors[player.color.mod(PlayerColors.size)]
    val labelColor = if (MaterialTheme.colorScheme.surface.luminance() > .5f) Color(color.red * .45f, color.green * .45f, color.blue * .45f) else color
    Box(Modifier.size(size.dp).background(color.copy(alpha = .14f), CircleShape).border(1.dp, color.copy(alpha = .35f), CircleShape), contentAlignment = Alignment.Center) {
        Text(player.name.take(2).uppercase(), color = labelColor, fontWeight = FontWeight.Bold)
    }
}
@Composable fun StatusPill(text: String, color: Color = MaterialTheme.colorScheme.secondary) {
    Surface(color = color.copy(alpha = .12f), shape = RoundedCornerShape(8.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = color, style = MaterialTheme.typography.labelMedium)
    }
}
@Composable fun GameHistoryCard(game: GameSummary, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val date = remember(game.createdAt, locale, zone) {
        historyDateFormatter.withLocale(locale).format(Instant.ofEpochMilli(game.createdAt).atZone(zone))
    }
    Card(onClick, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(game.name, style = MaterialTheme.typography.titleMedium); Muted("${game.format.label} · ${game.playerCount} players") }
                Icon(Icons.Outlined.ChevronRight, "Open game", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .18f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Muted("${game.roundCount} rounds · $date")
                }
                StatusPill(if (game.completed) "Completed" else "In progress")
                if (onDelete != null) IconButton(onDelete) { Icon(Icons.Outlined.DeleteOutline, "Delete ${game.name}") }
            }
        }
    }
}
@Composable fun EmptyState(title: String, message: String, icon: ImageVector = Icons.Outlined.Style) {
    Panel(Modifier.fillMaxWidth()) {
        Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium); Muted(message)
    }
}
@Composable fun ConfirmationDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onConfirm) { Text(confirm) } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
