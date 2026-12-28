package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.domain.Settlement
import com.example.ui.components.formatOdds
import com.example.ui.components.formatPoints
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens
import kotlin.math.min
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSlipSheet(
    selections: List<PickSelectionInput>,
    matchesById: Map<String, MatchEntity>,
    userBalance: Long,
    onRemoveLeg: (String) -> Unit,
    onClearAll: () -> Unit,
    onSubmit: (stakePoints: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stakeText by rememberSaveable { mutableStateOf("1000") }

    val stakePoints = stakeText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val multiplier = remember(selections) {
        selections.fold(1.0) { acc, leg -> acc * leg.lockedOdds }
    }
    val betTypeLabel = when {
        selections.size > 1 -> "MIX PARLAY • ${selections.size} LEGS"
        selections.firstOrNull()?.marketType == "ou" -> "SINGLE O/U"
        else -> "SINGLE BODY"
    }

    val tightestCap = remember(selections, matchesById) {
        selections.minOfOrNull { leg ->
            val m = matchesById[leg.matchId] ?: return@minOfOrNull Settlement.DEFAULT_MAX_PAYOUT_CAP
            val (sideExp, oppExp) = when (leg.marketType to leg.selection) {
                "body" to "home" -> m.homeExposure to m.awayExposure
                "body" to "away" -> m.awayExposure to m.homeExposure
                "ou" to "over" -> m.overExposure to m.underExposure
                else -> m.underExposure to m.overExposure
            }
            Settlement.computeDynamicRiskCap(m.baseMaxCap, sideExp, oppExp)
        } ?: 0L
    }

    val rawPotential = (stakePoints * multiplier).roundToLong()
    val isCapped = rawPotential > Settlement.DEFAULT_MAX_PAYOUT_CAP
    val potentialReturn = min(rawPotential, Settlement.DEFAULT_MAX_PAYOUT_CAP)
    val overBalance = stakePoints > userBalance
    val overCap = stakePoints > tightestCap
    val canSubmit = selections.isNotEmpty() && stakePoints > 0L && !overBalance && !overCap

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "PICK SLIP",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = betTypeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.oddsHighlight,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("clear_slip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear slip",
                            tint = tokens.loss,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close slip",
                        )
                    }
                }
            }

            // Selected legs
            selections.forEach { leg ->
                val m = matchesById[leg.matchId]
                val legCap = if (m != null) {
                    val (sExp, oExp) = when (leg.marketType to leg.selection) {
                        "body" to "home" -> m.homeExposure to m.awayExposure
                        "body" to "away" -> m.awayExposure to m.homeExposure
                        "ou" to "over" -> m.overExposure to m.underExposure
                        else -> m.underExposure to m.overExposure
                    }
                    Settlement.computeDynamicRiskCap(m.baseMaxCap, sExp, oExp)
                } else {
                    0L
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = leg.matchLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val lineStr = if (leg.marketType == "body") {
                                "Body ${Settlement.formatLine(leg.lockedLine)} • ${leg.selection.uppercase()}"
                            } else {
                                "O/U ${Settlement.formatUnsignedLine(leg.lockedLine)} • ${leg.selection.uppercase()}"
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = lineStr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Cap ${formatPoints(legCap)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.warning,
                                )
                            }
                        }
                        Text(
                            text = formatOdds(leg.lockedOdds),
                            style = MonoNumericStyle.copy(fontSize = 15.sp),
                            color = tokens.oddsHighlight,
                        )
                        IconButton(
                            onClick = { onRemoveLeg(leg.matchId) },
                            modifier = Modifier.testTag("remove_leg_${leg.matchId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove selection",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Entry Points Input
            OutlinedTextField(
                value = stakeText,
                onValueChange = { input -> stakeText = input.filter { it.isDigit() }.take(9) },
                label = { Text("Entry Virtual Points") },
                trailingIcon = {
                    Text(
                        text = "PTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.oddsHighlight,
                    focusedLabelColor = tokens.oddsHighlight,
                    cursorColor = tokens.oddsHighlight,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stake_points_input"),
            )

            // Quick amount presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(500L, 1_000L, 2_500L, 5_000L).forEach { preset ->
                    OutlinedButton(
                        onClick = { stakeText = preset.toString() },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = formatPoints(preset),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val maxAllowed = min(userBalance, tightestCap)
                        stakeText = maxAllowed.coerceAtLeast(0L).toString()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, tokens.oddsHighlight.copy(alpha = 0.6f)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "MAX",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.oddsHighlight,
                        maxLines = 1,
                    )
                }
            }

            // Summary Panel
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, tokens.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SummaryRow("Available Balance", "${formatPoints(userBalance)} pts")
                    SummaryRow("Tightest Dynamic Cap", "${formatPoints(tightestCap)} pts")
                    SummaryRow("Combined Multiplier", "${formatOdds(multiplier)}x")
                    HorizontalDivider(color = tokens.cardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Projected Return",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${formatPoints(potentialReturn)} pts",
                            style = MonoNumericStyle.copy(fontSize = 18.sp),
                            color = tokens.oddsHighlight,
                        )
                    }
                    if (isCapped) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = tokens.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Clamped to max cap (${formatPoints(Settlement.DEFAULT_MAX_PAYOUT_CAP)} pts).",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.warning,
                            )
                        }
                    }
                }
            }

            if (overBalance || overCap) {
                Text(
                    text = if (overBalance) {
                        "Entry exceeds your available virtual points (${formatPoints(userBalance)} pts)."
                    } else {
                        "Entry exceeds the dynamic risk cap (${formatPoints(tightestCap)} pts)."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.loss,
                )
            }

            Button(
                onClick = { onSubmit(stakePoints) },
                enabled = canSubmit,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.oddsHighlight,
                    contentColor = tokens.onOddsHighlight,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_pick_slip_button"),
            ) {
                Text(
                    text = "Lock Pick Slip • ${formatPoints(stakePoints)} pts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            Text(
                text = "Virtual prediction points only • no cash value • atomic kickoff verification.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
