package dev.freeranger.range.lift.ui.tools

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.RepMax
import dev.freeranger.range.lift.ui.common.LiftTitle
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import kotlin.math.roundToInt

/**
 * From any set to any other: the weight and reps of one set give what could be lifted for 1 to
 * 12 reps, each with its share of the one-rep max. The reps typed in are highlighted.
 */
@Composable
fun RepMaxScreen(onBack: () -> Unit, initialWeight: String = "", initialReps: String = "") {
    val format = rememberLiftFormat()
    var weight by rememberSaveable { mutableStateOf(initialWeight) }
    var reps by rememberSaveable { mutableStateOf(initialReps) }
    val kg = format.parseWeight(weight)?.takeIf { it > 0 }
    val count = reps.toIntOrNull()?.takeIf { it > 0 }
    val max = if (kg != null && count != null) RepMax.oneRepMax(kg, count) else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { LiftTopBar(onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = RangeSpace.s4),
        ) {
            LiftTitle(stringResource(R.string.rep_max_title), large = false, modifier = Modifier.padding(bottom = RangeSpace.s4))
            RangeCard {
                InputRow(
                    label = stringResource(R.string.unit_kg_label),
                    value = weight,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() || c == '.' || c == ',' }) weight = it },
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                )
                RangeCardDivider(inset = RangeSpace.s4)
                InputRow(
                    label = stringResource(R.string.measure_reps),
                    value = reps,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) reps = it },
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                )
            }
            AnimatedVisibility(
                max != null,
                enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
            ) {
                // Keeps the last table while it folds away.
                var shown by remember { mutableStateOf(max ?: 0.0) }
                if (max != null) shown = max
                Column {
                    RangeCard(Modifier.padding(top = RangeSpace.s4)) {
                        RepMax.REPS.forEachIndexed { index, n ->
                            // No inset line next to the typed row's tint, which would leave a notch at its edge (REPS is a run of numbers, so the row above is n - 1).
                            if (index > 0 && n != count && n - 1 != count) RangeCardDivider(inset = RangeSpace.s4)
                            RepRow(n, RepMax.rounded(RepMax.weightFor(shown, n)), RepMax.weightFor(shown, n) / shown, n == count, format::kg, format::reps)
                        }
                    }
                }
            }
        }
    }
}

/** One number to type, its label on the left and its field on the right. */
@Composable
private fun InputRow(label: String, value: String, onValueChange: (String) -> Unit, keyboardType: KeyboardType, imeAction: ImeAction) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val border by animateColorAsState(if (focused) colors.primary else Color.Transparent, RangeMotion.fade(), label = "inputBorder")
    // Flat once a number is in, lined up at the row's end like a value; a box only while empty or typed in.
    val fill by animateColorAsState(if (focused || value.isEmpty()) colors.surfaceContainerHigh else colors.surfaceContainerHigh.copy(alpha = 0f), RangeMotion.fade(), label = "inputFill")
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = RangeSpace.s4, end = RangeSpace.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.width(112.dp).height(40.dp).semantics { contentDescription = label },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface, textAlign = TextAlign.End, fontFeatureSettings = "tnum"),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            interactionSource = interactions,
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxSize().clip(shape).background(fill).border(1.5.dp, border, shape).padding(horizontal = RangeSpace.s3),
                    contentAlignment = Alignment.CenterEnd,
                ) { field() }
            },
        )
    }
}

/** "5 reps   84 kg   86%", in the accent when it's the set typed in. */
@Composable
private fun RepRow(reps: Int, kg: Double, share: Double, typed: Boolean, weight: (Double) -> String, label: (Int) -> String) {
    val colors = MaterialTheme.colorScheme
    val text by animateColorAsState(if (typed) colors.primary else colors.onSurface, RangeMotion.fade(), label = "repText")
    val background by animateColorAsState(if (typed) colors.primary.copy(alpha = 0.1f) else Color.Transparent, RangeMotion.fade(), label = "repBackground")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(background)
            .padding(horizontal = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label(reps), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = text)
        AnimatedContent(kg, transitionSpec = { RangeMotion.roll(targetState > initialState) using SizeTransform(clip = false) }, label = "repWeight") { shown ->
            Text(
                weight(shown),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = text,
                textAlign = TextAlign.End,
            )
        }
        Text(
            "${(share * 100).roundToInt()}%",
            Modifier.width(56.dp),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = if (typed) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}
