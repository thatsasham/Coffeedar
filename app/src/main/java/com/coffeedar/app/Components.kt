package com.coffeedar.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Estrelinhas da nota. Se [onRatingChange] for nulo, e so leitura. */
@Composable
fun StarRating(
    rating: Int,
    modifier: Modifier = Modifier,
    starSize: Int = 20,
    onRatingChange: ((Int) -> Unit)? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        (1..5).forEach { index ->
            val marcada = index <= rating
            Icon(
                imageVector = if (marcada) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Nota $index",
                tint = if (marcada) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .size(starSize.dp)
                    .then(
                        if (onRatingChange != null) {
                            Modifier.clickable { onRatingChange(if (rating == index) 0 else index) }
                        } else {
                            Modifier
                        }
                    ),
            )
        }
    }
}

@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier) {
    val fundo = when (verdict) {
        Verdict.VOLTARIA -> Color(0xFF2E7D32)
        Verdict.TALVEZ -> Color(0xFFB98900)
        Verdict.NAO_VOLTARIA -> Color(0xFFB3261E)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(fundo.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = verdict.emoji, style = MaterialTheme.typography.labelLarge)
            Text(
                text = verdict.label,
                style = MaterialTheme.typography.labelLarge,
                color = fundo,
            )
        }
    }
}
