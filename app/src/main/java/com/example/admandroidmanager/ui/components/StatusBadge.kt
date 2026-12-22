package com.example.admandroidmanager.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.ui.theme.Tone

/** An outlined pill in the tone's colour, like the web's StatusBadge.vue. */
@Composable
fun StatusBadge(label: String, tone: Tone, modifier: Modifier = Modifier) {
    val color = tone.color
    Text(
        label,
        color = color,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        modifier = modifier
            .border(1.dp, color, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
