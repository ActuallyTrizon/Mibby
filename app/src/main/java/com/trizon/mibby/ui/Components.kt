package com.trizon.mibby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun ControlSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    formatValue: (Float) -> String,
    onValueChangeFinished: (Float) -> Unit,
    steps: Int = 0,
) {
    var dragging by remember { mutableStateOf(false) }
    var sliderValue by remember(valueRange.start, valueRange.endInclusive) {
        mutableStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
    }

    LaunchedEffect(enabled) {
        if (!enabled) dragging = false
    }
    LaunchedEffect(value, dragging, valueRange.start, valueRange.endInclusive) {
        if (!dragging) sliderValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    }

    val shownValue = sliderValue.coerceIn(valueRange.start, valueRange.endInclusive)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = formatValue(shownValue),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = shownValue,
            onValueChange = { newValue ->
                dragging = true
                sliderValue = newValue.coerceIn(valueRange.start, valueRange.endInclusive)
            },
            onValueChangeFinished = {
                dragging = false
                onValueChangeFinished(shownValue)
            },
            valueRange = valueRange,
            enabled = enabled,
            steps = steps,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = formatValue(shownValue)
            },
        )
    }
}
