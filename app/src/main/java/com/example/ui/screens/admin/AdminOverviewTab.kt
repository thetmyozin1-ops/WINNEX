package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AdminAuditLogEntity
import com.example.data.MatchEntity
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.example.domain.Settlement
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatPoints
import com.example.ui.components.formatShortDateTime
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens

@Composable
fun AdminOverviewTab(
    users: List<UserEntity>,
    matches: List<MatchEntity>,
    slips: List<SlipWithLegs>,
    auditLogs: List<AdminAuditLogEntity>,
) {
    val tokens = WinnexThemeTokens.colors
    val userStats = remember(users) {
        var totalIssued = 0L
        var playerCount = 0
        for (u in users) {
            totalIssued += u.pointBalance
            if (u.role == "player") playerCount++
        }
        formatPoints(totalIssued) to playerCount
    }
    val slipStats = remember(slips) {
        var exposure = 0L
        var openCount = 0
        for (s in slips) {
            if (s.slip.status == "pending") {
                exposure += s.slip.potentialPayout
                openCount++
            }
        }
        formatPoints(exposure) to openCount
    }
    val matchStats = remember(matches) {
        val imbalanced = mutableListOf<MatchEntity>()
        var openCount = 0
        var settledCount = 0
        for (m in matches) {
            when (m.status) {
                "scheduled" -> {
                    openCount++
                    if (Settlement.isExposureImbalanced(m.homeExposure, m.awayExposure) ||
                        Settlement.isExposureImbalanced(m.overExposure, m.underExposure)
                    ) {
                        imbalanced.add(m)
                    }
                }
                "finished", "void" -> settledCount++
            }
        }
        AdminMatchStats(imbalanced, openCount, settledCount)
    }
    val recentLogs = remember(auditLogs) { auditLogs.take(20) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(contentType = "kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiCard(
                        title = "ISSUED POINTS",
                        value = userStats.first,
                        subtitle = "${userStats.second} player accounts",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accent = tokens.oddsHighlight,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "PENDING EXPOSURE",
                        value = slipStats.first,
                        subtitle = "${slipStats.second} open slips",
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accent = tokens.info,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiCard(
                        title = "IMBALANCED",
                        value = matchStats.imbalanced.size.toString(),
                        subtitle = "Ratio ≥ 68% watchlist",
                        icon = Icons.Rounded.Warning,
                        accent = if (matchStats.imbalanced.isNotEmpty()) tokens.warning else tokens.win,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "MATCHES",
                        value = "${matchStats.openCount} / ${matches.size}",
                        subtitle = "${matchStats.settledCount} settled/void",
                        icon = Icons.Rounded.SportsSoccer,
                        accent = tokens.win,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(contentType = "section_header") {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "EXPOSURE WATCHLIST",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (matchStats.imbalanced.isEmpty()) {
            item(contentType = "empty_state") {
                EmptyStateCard(
                    title = "Balanced books",
                    message = "No scheduled fixtures currently exceed the 68% side exposure threshold.",
                )
            }
        } else {
            items(matchStats.imbalanced, key = { it.id }, contentType = { "imbalance_card" }) { match ->
                ImbalanceWatchCard(match = match)
            }
        }

        item(contentType = "section_header") {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = tokens.oddsHighlight,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "RECENT AUDIT LOGS",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (recentLogs.isEmpty()) {
            item(contentType = "empty_state") {
                EmptyStateCard(
                    title = "No audit events yet",
                    message = "Point grants, match creations, settlements, voids, and re-settlements are logged here.",
                )
            }
        } else {
            items(recentLogs, key = { it.id }, contentType = { "audit_log" }) { log ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = log.action,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.oddsHighlight,
                            )
                            Text(
                                text = formatShortDateTime(log.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = log.payload,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = value,
                style = MonoNumericStyle.copy(fontSize = 20.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ImbalanceWatchCard(match: MatchEntity) {
    val tokens = WinnexThemeTokens.colors
    val shares = remember(match.homeExposure, match.awayExposure, match.overExposure, match.underExposure) {
        val bodyTotal = (match.homeExposure + match.awayExposure).coerceAtLeast(1L)
        val homeShare = (match.homeExposure.toFloat() / bodyTotal.toFloat()).coerceIn(0.05f, 0.95f)
        val ouTotal = (match.overExposure + match.underExposure).coerceAtLeast(1L)
        val overShare = (match.overExposure.toFloat() / ouTotal.toFloat()).coerceIn(0.05f, 0.95f)
        homeShare to overShare
    }
    val (homeShare, overShare) = shares

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${match.homeTeam} vs ${match.awayTeam}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = tokens.warningContainer,
                ) {
                    Text(
                        text = "FLAGGED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.warning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            ExposureSplitBar(
                labelA = "Home ${formatPoints(match.homeExposure)}",
                labelB = "Away ${formatPoints(match.awayExposure)}",
                shareA = homeShare,
                colorA = tokens.warning,
                colorB = tokens.neutralContainer,
            )
            ExposureSplitBar(
                labelA = "Over ${formatPoints(match.overExposure)}",
                labelB = "Under ${formatPoints(match.underExposure)}",
                shareA = overShare,
                colorA = tokens.info,
                colorB = tokens.neutralContainer,
            )
        }
    }
}

@Composable
private fun ExposureSplitBar(
    labelA: String,
    labelB: String,
    shareA: Float,
    colorA: Color,
    colorB: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(labelA, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(labelB, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        ) {
            Box(
                modifier = Modifier
                    .weight(shareA)
                    .height(8.dp)
                    .background(colorA),
            )
            Box(
                modifier = Modifier
                    .weight(1f - shareA)
                    .height(8.dp)
                    .background(colorB),
            )
        }
    }
}

private data class AdminMatchStats(
    val imbalanced: List<MatchEntity>,
    val openCount: Int,
    val settledCount: Int,
)
