package dev.freeranger.range.lift.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace

/** A figure on a [StatsCard]: "Volume" and "6,026 kg". */
data class Stat(val label: String, val value: String)

/**
 * A row of figures on a card, split by hairlines: a week's workouts and volume, a workout's
 * duration and sets. A figure that changes rolls to its new value.
 */
@Composable
fun StatsCard(stats: List<Stat>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    RangeCard(modifier) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            stats.forEachIndexed { index, stat ->
                if (index > 0) VerticalDivider(color = colors.outlineVariant)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = RangeSpace.s3 + 2.dp, vertical = RangeSpace.s3)
                        .semantics(mergeDescendants = true) {},
                ) {
                    AnimatedContent(
                        stat.value,
                        transitionSpec = { RangeMotion.roll(up = true) using SizeTransform(clip = false) },
                        label = "stat",
                    ) { shown ->
                        // Shrinks to fit rather than cutting off a long value like "12,400 kg".
                        Text(
                            shown,
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.headlineSmall.fontSize),
                        )
                    }
                    Text(stat.label, modifier = Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
