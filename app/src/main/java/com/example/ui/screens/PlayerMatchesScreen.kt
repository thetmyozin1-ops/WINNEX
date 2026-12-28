package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.domain.Settlement
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatKickoffLocal
import com.example.ui.components.formatOdds
import com.example.ui.components.formatPoints
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens

enum class MatchFilter(val label: String) {
    ALL("All"),
    OPEN("Open"),
    LOCKED("Locked"),
    SETTLED("Settled"),
}

@Composable
fun PlayerMatchesScreen(
    matches: List<MatchEntity>,
    slipSelections: Map<String, PickSelectionInput>,
    nowMs: Long,
    onToggleSelection: (MatchEntity, String, String) -> Unit,
    onOpenSlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    var activeFilter by rememberSaveable { mutableStateOf(MatchFilter.ALL) }

    val filteredMatches = remember(matches, activeFilter, nowMs) {
        when (activeFilter) {
            MatchFilter.ALL -> matches
            MatchFilter.OPEN -> matches.filter { it.status == "scheduled" && nowMs < it.kickoffAt }
            MatchFilter.LOCKED -> matches.filter { it.status == "scheduled" && nowMs >= it.kickoffAt }
            MatchFilter.SETTLED -> matches.filter { it.status == "finished" || it.status == "void" }
        }
    }

    val openCount = remember(matches, nowMs) {
        matches.count { it.status == "scheduled" && nowMs < it.kickoffAt }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (slipSelections.isNotEmpty()) 104.dp else 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                // Header info strip
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "MATCHDAY BOARD",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Body quarter lines & O/U • Mix up to 10 fixtures",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.winContainer,
                        ) {
                            Text(
                                text = "$openCount OPEN",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.win,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MatchFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { activeFilter = filter },
                                label = {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.oddsHighlightContainer,
                                    selectedLabelColor = tokens.oddsHighlight,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("match_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (filteredMatches.isEmpty()) {
                item(contentType = "empty_state") {
                    EmptyStateCard(
                        title = "No fixtures in this view",
                        message = "Switch filters or check back once the club admin publishes upcoming matches.",
                    )
                }
            } else {
                items(
                    items = filteredMatches,
                    key = { it.id },
                    contentType = { "match_card" },
                ) { match ->
                    MatchMarketCard(
                        match = match,
                        selectedLeg = slipSelections[match.id],
                        nowMs = nowMs,
                        onToggleSelection = onToggleSelection,
                    )
                }
            }
        }

        // Docked floating Pick Slip Bar
        val slipSummary = remember(slipSelections) {
            if (slipSelections.isEmpty()) {
                null
            } else {
                val legCount = slipSelections.size
                val multiplier = slipSelections.values.fold(1.0) { acc, leg -> acc * leg.lockedOdds }
                val typeLabel = when {
                    legCount > 1 -> "MIX • $legCount LEGS"
                    slipSelections.values.first().marketType == "ou" -> "SINGLE O/U"
                    else -> "SINGLE BODY"
                }
                typeLabel to formatOdds(multiplier)
            }
        }

        AnimatedVisibility(
            visible = slipSummary != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 600.dp),
        ) {
            val (typeLabel, formattedMultiplier) = slipSummary ?: ("SINGLE" to "1.00")

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, tokens.oddsHighlight),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = tokens.oddsHighlight,
                            maxLines = 1,
                        )
                        Text(
                            text = "Multiplier ${formattedMultiplier}x",
                            style = MonoNumericStyle.copy(fontSize = 15.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = onOpenSlip,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.oddsHighlight,
                            contentColor = tokens.onOddsHighlight,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_pick_slip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Pick Slip",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchMarketCard(
    match: MatchEntity,
    selectedLeg: PickSelectionInput?,
    nowMs: Long,
    onToggleSelection: (MatchEntity, String, String) -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    val isLocked = match.status == "scheduled" && nowMs >= match.kickoffAt
    val isOpen = match.status == "scheduled" && nowMs < match.kickoffAt

    val marketMeta = remember(
        match.baseMaxCap,
        match.homeExposure,
        match.awayExposure,
        match.overExposure,
        match.underExposure,
        match.bodyLine,
        match.ouLine,
        match.kickoffAt,
        match.league,
        match.homeTeam,
        match.awayTeam,
    ) {
        MatchCardMeta(
            leagueUpper = match.league.uppercase(),
            fixtureTitle = "${match.homeTeam}  vs  ${match.awayTeam}",
            kickoffLabel = formatKickoffLocal(match.kickoffAt),
            bodyLineHome = Settlement.formatLine(match.bodyLine),
            bodyLineAway = Settlement.formatLine(-match.bodyLine),
            ouLineText = Settlement.formatUnsignedLine(match.ouLine),
            imbalanced = Settlement.isExposureImbalanced(match.homeExposure, match.awayExposure) ||
                Settlement.isExposureImbalanced(match.overExposure, match.underExposure),
            homeCap = Settlement.computeDynamicRiskCap(match.baseMaxCap, match.homeExposure, match.awayExposure),
            awayCap = Settlement.computeDynamicRiskCap(match.baseMaxCap, match.awayExposure, match.homeExposure),
            overCap = Settlement.computeDynamicRiskCap(match.baseMaxCap, match.overExposure, match.underExposure),
            underCap = Settlement.computeDynamicRiskCap(match.baseMaxCap, match.underExposure, match.overExposure),
        )
    }

    val onBodyHome = remember(match, onToggleSelection) { { onToggleSelection(match, "body", "home") } }
    val onBodyAway = remember(match, onToggleSelection) { { onToggleSelection(match, "body", "away") } }
    val onOuOver = remember(match, onToggleSelection) { { onToggleSelection(match, "ou", "over") } }
    val onOuUnder = remember(match, onToggleSelection) { { onToggleSelection(match, "ou", "under") } }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selectedLeg != null) 1.5.dp else 1.dp,
            color = if (selectedLeg != null) tokens.oddsHighlight else tokens.cardBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("match_card_${match.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // League + Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = marketMeta.leagueUpper,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.oddsHighlight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isOpen && marketMeta.imbalanced) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "High exposure imbalance",
                            tint = tokens.warning,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                when {
                    match.status == "void" -> OutcomeBadge("void")
                    match.status == "finished" -> OutcomeBadge("finished")
                    isLocked -> OutcomeBadge("locked")
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tokens.winContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = tokens.win,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = formatCountdown(match.kickoffAt, nowMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.win,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Teams & Score / Kickoff Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = marketMeta.fixtureTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isLocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Kickoff locked",
                                tint = tokens.warning,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = if (match.status == "finished" && match.homeScore != null && match.awayScore != null) {
                                "Final 90' • v${match.settlementVersion}"
                            } else {
                                marketMeta.kickoffLabel
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                if (match.status == "finished" && match.homeScore != null && match.awayScore != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, tokens.cardBorder),
                    ) {
                        Text(
                            text = "${match.homeScore} - ${match.awayScore}",
                            style = MonoNumericStyle.copy(fontSize = 18.sp),
                            color = tokens.oddsHighlight,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Myanmar Body / Handicap Market
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isOpen) 1f else 0.55f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.market_body).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = tokens.oddsHighlightContainer,
                        ) {
                            Text(
                                text = "MM ${match.mmOddsLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.oddsHighlight,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "Line ${marketMeta.bodyLineHome}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarketOddsButton(
                        label = match.homeTeam,
                        subLabel = "Body ${marketMeta.bodyLineHome}",
                        odds = match.homeOdds,
                        capPoints = marketMeta.homeCap,
                        selected = selectedLeg?.marketType == "body" && selectedLeg.selection == "home",
                        enabled = isOpen,
                        onClick = onBodyHome,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_${match.id}_body_home"),
                    )
                    MarketOddsButton(
                        label = match.awayTeam,
                        subLabel = "Body ${marketMeta.bodyLineAway}",
                        odds = match.awayOdds,
                        capPoints = marketMeta.awayCap,
                        selected = selectedLeg?.marketType == "body" && selectedLeg.selection == "away",
                        enabled = isOpen,
                        onClick = onBodyAway,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_${match.id}_body_away"),
                    )
                }
            }

            // Over / Under (ဂိုးပေါင်း) Market
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isOpen) 1f else 0.55f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.market_ou),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${marketMeta.ouLineText} O/U",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarketOddsButton(
                        label = "Over ${marketMeta.ouLineText}",
                        subLabel = "ဂိုးပေါ်",
                        odds = match.overOdds,
                        capPoints = marketMeta.overCap,
                        selected = selectedLeg?.marketType == "ou" && selectedLeg.selection == "over",
                        enabled = isOpen,
                        onClick = onOuOver,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_${match.id}_ou_over"),
                    )
                    MarketOddsButton(
                        label = "Under ${marketMeta.ouLineText}",
                        subLabel = "ဂိုးအောက်",
                        odds = match.underOdds,
                        capPoints = marketMeta.underCap,
                        selected = selectedLeg?.marketType == "ou" && selectedLeg.selection == "under",
                        enabled = isOpen,
                        onClick = onOuUnder,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_${match.id}_ou_under"),
                    )
                }
            }

            if (isLocked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.warningContainer, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = tokens.warning,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Auto-Kickoff Lock active • awaiting official 90' result",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = tokens.warning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketOddsButton(
    label: String,
    subLabel: String,
    odds: Double,
    capPoints: Long,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    val containerColor = if (selected) tokens.oddsHighlight else MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = if (selected) tokens.oddsHighlight else tokens.cardBorder
    val primaryText = if (selected) tokens.onOddsHighlight else MaterialTheme.colorScheme.onSurface
    val secondaryText = if (selected) tokens.onOddsHighlight.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatOdds(odds),
                    style = MonoNumericStyle.copy(fontSize = 13.sp),
                    color = if (selected) tokens.onOddsHighlight else tokens.oddsHighlight,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Cap ${formatPoints(capPoints)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = secondaryText,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class MatchCardMeta(
    val leagueUpper: String,
    val fixtureTitle: String,
    val kickoffLabel: String,
    val bodyLineHome: String,
    val bodyLineAway: String,
    val ouLineText: String,
    val imbalanced: Boolean,
    val homeCap: Long,
    val awayCap: Long,
    val overCap: Long,
    val underCap: Long,
)
