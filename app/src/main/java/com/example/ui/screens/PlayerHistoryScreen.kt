package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PointLedgerEntity
import com.example.data.SlipWithLegs
import com.example.domain.Settlement
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.formatOdds
import com.example.ui.components.formatPoints
import com.example.ui.components.formatShortDateTime
import com.example.ui.components.formatSignedPoints
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens

@Composable
fun PlayerHistoryScreen(
    slips: List<SlipWithLegs>,
    ledger: List<PointLedgerEntity>,
    onOpenPointsInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ACTIVITY & LEDGER",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Immutable virtual point entries & slip outcomes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onOpenPointsInfo,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, tokens.cardBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_points_info_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Club Info", style = MaterialTheme.typography.labelLarge)
            }
        }

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = tokens.oddsHighlight,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Pick Slips (${slips.size})", maxLines = 1) },
                modifier = Modifier.testTag("history_tab_slips"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Point Ledger (${ledger.size})", maxLines = 1) },
                modifier = Modifier.testTag("history_tab_ledger"),
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (slips.isEmpty()) {
                    item(contentType = "empty_state") {
                        EmptyStateCard(
                            title = "No pick slips yet",
                            message = "Select Body or Over/Under markets on the Matches tab to lock your first slip.",
                        )
                    }
                } else {
                    items(slips, key = { it.slip.id }, contentType = { "slip_card" }) { item ->
                        SlipHistoryCard(slipWithLegs = item)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (ledger.isEmpty()) {
                    item(contentType = "empty_state") {
                        EmptyStateCard(
                            title = "No ledger activity",
                            message = "Point adjustments, slip entries, and settlements appear here automatically.",
                        )
                    }
                } else {
                    items(ledger, key = { it.id }, contentType = { "ledger_row" }) { entry ->
                        LedgerRowCard(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlipHistoryCard(slipWithLegs: SlipWithLegs) {
    val tokens = WinnexThemeTokens.colors
    val slip = slipWithLegs.slip
    var expanded by rememberSaveable(slip.id) { mutableStateOf(slip.status == "pending") }
    val createdAtText = remember(slip.createdAt) { formatShortDateTime(slip.createdAt) }
    val betTypeLabel = remember(slip.betType) { slip.betType.uppercase() }
    val stakeText = remember(slip.stakePoints) { "${formatPoints(slip.stakePoints)} pts" }
    val multiplierText = remember(slip.lockedMultiplier) { "${formatOdds(slip.lockedMultiplier)}x" }
    val shownPoints = if (slip.status == "pending") slip.potentialPayout else slip.actualPayout
    val shownPointsText = remember(shownPoints) { "${formatPoints(shownPoints)} pts" }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = betTypeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    OutcomeBadge(status = slip.status)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = createdAtText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse legs" else "Expand legs",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Entry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stakeText,
                        style = MonoNumericStyle.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Odds",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = multiplierText,
                        style = MonoNumericStyle.copy(fontSize = 14.sp),
                        color = tokens.oddsHighlight,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (slip.status == "pending") "Projected" else "Returned",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = shownPointsText,
                        style = MonoNumericStyle.copy(fontSize = 14.sp),
                        color = if (slip.status == "lost") tokens.loss else tokens.win,
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = tokens.cardBorder)
                    slipWithLegs.legs.forEach { leg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = leg.matchLabel.ifEmpty { leg.matchId },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val detail = if (leg.marketType == "body") {
                                    "Body ${leg.selection.uppercase()} (${Settlement.formatLine(leg.lockedLine)}) @ ${formatOdds(leg.lockedOdds)}"
                                } else {
                                    "O/U ${leg.selection.uppercase()} ${Settlement.formatUnsignedLine(leg.lockedLine)} @ ${formatOdds(leg.lockedOdds)}"
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutcomeBadge(status = leg.legOutcome)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerRowCard(entry: PointLedgerEntity) {
    val tokens = WinnexThemeTokens.colors
    val isPositive = entry.deltaPoints >= 0L
    val iconBg = if (isPositive) tokens.winContainer else tokens.lossContainer
    val iconTint = if (isPositive) tokens.win else tokens.loss
    val entryTypeLabel = remember(entry.entryType) { entry.entryType.replace("_", " ").uppercase() }
    val metaText = remember(entry.createdAt, entry.refId) {
        "${formatShortDateTime(entry.createdAt)}${if (!entry.refId.isNullOrBlank()) " • Ref: ${entry.refId}" else ""}"
    }
    val deltaText = remember(entry.deltaPoints) { formatSignedPoints(entry.deltaPoints) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = if (isPositive) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.padding(9.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entryTypeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!entry.note.isNullOrBlank()) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = deltaText,
                style = MonoNumericStyle.copy(fontSize = 14.sp),
                color = if (isPositive) tokens.win else tokens.loss,
                maxLines = 1,
            )
        }
    }
}
