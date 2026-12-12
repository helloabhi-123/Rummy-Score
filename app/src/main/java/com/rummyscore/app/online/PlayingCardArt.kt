package com.rummyscore.app.online

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rummyscore.app.R

private val sFaces = intArrayOf(
    R.drawable.playing_s_1,
    R.drawable.playing_s_2,
    R.drawable.playing_s_3,
    R.drawable.playing_s_4,
    R.drawable.playing_s_5,
    R.drawable.playing_s_6,
    R.drawable.playing_s_7,
    R.drawable.playing_s_8,
    R.drawable.playing_s_9,
    R.drawable.playing_s_10,
    R.drawable.playing_s_11,
    R.drawable.playing_s_12,
    R.drawable.playing_s_13
)

private val hFaces = intArrayOf(
    R.drawable.playing_h_1,
    R.drawable.playing_h_2,
    R.drawable.playing_h_3,
    R.drawable.playing_h_4,
    R.drawable.playing_h_5,
    R.drawable.playing_h_6,
    R.drawable.playing_h_7,
    R.drawable.playing_h_8,
    R.drawable.playing_h_9,
    R.drawable.playing_h_10,
    R.drawable.playing_h_11,
    R.drawable.playing_h_12,
    R.drawable.playing_h_13
)

private val dFaces = intArrayOf(
    R.drawable.playing_d_1,
    R.drawable.playing_d_2,
    R.drawable.playing_d_3,
    R.drawable.playing_d_4,
    R.drawable.playing_d_5,
    R.drawable.playing_d_6,
    R.drawable.playing_d_7,
    R.drawable.playing_d_8,
    R.drawable.playing_d_9,
    R.drawable.playing_d_10,
    R.drawable.playing_d_11,
    R.drawable.playing_d_12,
    R.drawable.playing_d_13
)

private val cFaces = intArrayOf(
    R.drawable.playing_c_1,
    R.drawable.playing_c_2,
    R.drawable.playing_c_3,
    R.drawable.playing_c_4,
    R.drawable.playing_c_5,
    R.drawable.playing_c_6,
    R.drawable.playing_c_7,
    R.drawable.playing_c_8,
    R.drawable.playing_c_9,
    R.drawable.playing_c_10,
    R.drawable.playing_c_11,
    R.drawable.playing_c_12,
    R.drawable.playing_c_13
)

internal fun cardFaceResource(id: String): Int? {
    val parts = id.split(':')
    if (parts.size != 3 || parts[0] !in listOf("0", "1")) return null
    val rank = parts[2].toIntOrNull() ?: return null
    if (parts[1] == "J" && rank == 0) {
        return if (parts[0] == "0") R.drawable.playing_joker_black else R.drawable.playing_joker_red
    }
    val suit = when (parts[1]) {
        "S" -> sFaces
        "H" -> hFaces
        "D" -> dFaces
        "C" -> cFaces
        else -> return null
    }
    return suit.getOrNull(rank - 1)
}

@Composable internal fun CardBack(modifier: Modifier) {
    CardArtwork(R.drawable.premium_card_back, modifier, null, false, null)
}

@Composable internal fun RealPlayingCard(
    id: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    description: String = cardLabel(id),
    onClick: (() -> Unit)? = null
) {
    val face = cardFaceResource(id) ?: return
    CardArtwork(face, modifier, description, selected, onClick)
}

/** The piles need readable indices even when the whole table is scaled down. */
@Composable internal fun TableCardFace(id: String, modifier: Modifier) {
    val label = cardLabel(id)
    val suit = label.last()
    val isJoker = label == "★ Joker"
    val ink = if (suit == '♥' || suit == '♦' || (isJoker && id.startsWith("1:"))) {
        Color(0xFFAD1624)
    } else Color(0xFF151923)
    val density = LocalDensity.current
    val rankSize = with(density) { (if (isJoker) 9.dp else 17.dp).toSp() }
    val suitSize = with(density) { 22.dp.toSp() }
    Surface(
        modifier.clearAndSetSemantics { contentDescription = label },
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFFFFDF5),
        border = BorderStroke(1.dp, Color(0xFFE2D8BE)),
        shadowElevation = 2.dp,
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (isJoker) "JOKER" else label.dropLast(1), color = ink,
                fontSize = rankSize, lineHeight = rankSize, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(if (isJoker) "★" else suit.toString(), color = ink,
                fontSize = suitSize, lineHeight = suitSize, maxLines = 1)
        }
    }
}

@Composable private fun CardArtwork(
    resource: Int,
    modifier: Modifier,
    description: String?,
    selected: Boolean,
    onClick: (() -> Unit)?
) {
    Surface(
        modifier.then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)),
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFFFFDF5),
        shadowElevation = 2.dp,
        border = if (selected) BorderStroke(3.dp, Color(0xFFFFC447)) else null
    ) {
        Image(painterResource(resource), description, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    }
}
