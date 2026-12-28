package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.WinnexThemeMode
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.PitchBg
import com.example.ui.theme.PitchEmerald
import com.example.ui.theme.StadiumBg
import com.example.ui.theme.StadiumEmerald
import com.example.ui.theme.TurfAmber
import com.example.ui.theme.TurfBg
import com.example.ui.theme.WinnexThemeTokens
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val integerFormatterLocal = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(Locale.US)
}

private val kickoffFormatterLocal = ThreadLocal.withInitial {
    SimpleDateFormat("EEE, MMM d • HH:mm", Locale.getDefault())
}

private val shortDateFormatterLocal = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
}

fun formatPoints(points: Long): String = integerFormatterLocal.get()!!.format(points)

fun formatSignedPoints(delta: Long): String {
    val prefix = if (delta > 0) "+" else ""
    return "$prefix${integerFormatterLocal.get()!!.format(delta)}"
}

fun formatOdds(odds: Double): String = String.format(Locale.US, "%.2f", odds)

fun formatKickoffLocal(timestampMs: Long): String =
    kickoffFormatterLocal.get()!!.format(Date(timestampMs))

fun formatShortDateTime(timestampMs: Long): String =
    shortDateFormatterLocal.get()!!.format(Date(timestampMs))

fun formatCountdown(kickoffAtMs: Long, nowMs: Long): String {
    val diffMs = kickoffAtMs - nowMs
    if (diffMs <= 0L) return "LOCKED"
    val totalMinutes = diffMs / 60_000L
    val days = totalMinutes / (60 * 24)
    val hours = (totalMinutes % (60 * 24)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes.coerceAtLeast(1)}m"
    }
}

@Composable
fun ThemeSwitcherButton(
    currentTheme: WinnexThemeMode,
    onSelectTheme: (WinnexThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("theme_switcher_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = stringResource(R.string.action_theme),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            WinnexThemeMode.entries.forEach { mode ->
                val swatchBg = when (mode) {
                    WinnexThemeMode.PITCH_DARK -> PitchBg
                    WinnexThemeMode.STADIUM_LIGHT -> StadiumBg
                    WinnexThemeMode.EMERALD_NIGHT -> TurfBg
                }
                val swatchAccent = when (mode) {
                    WinnexThemeMode.PITCH_DARK -> PitchEmerald
                    WinnexThemeMode.STADIUM_LIGHT -> StadiumEmerald
                    WinnexThemeMode.EMERALD_NIGHT -> TurfAmber
                }
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(swatchBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(swatchAccent),
                                )
                            }
                            Column {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    trailingIcon = {
                        if (mode == currentTheme) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = WinnexThemeTokens.colors.oddsHighlight,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        onSelectTheme(mode)
                        expanded = false
                    },
                    modifier = Modifier.testTag("theme_option_${mode.wireName}"),
                )
            }
        }
    }
}

@Composable
fun VirtualPointsPill(
    points: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = tokens.oddsHighlightContainer,
        border = BorderStroke(1.dp, tokens.oddsHighlight.copy(alpha = 0.4f)),
        modifier = modifier.testTag("points_balance_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountBalanceWallet,
                contentDescription = "Virtual points balance",
                tint = tokens.oddsHighlight,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "${formatPoints(points)} pts",
                style = MonoNumericStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun OutcomeBadge(
    status: String,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    val (bg, fg, label) = when (status.lowercase(Locale.US)) {
        "won", "full_win" -> Triple(tokens.winContainer, tokens.win, "FULL WIN")
        "half_won", "half_win" -> Triple(tokens.warningContainer, tokens.warning, "HALF WIN")
        "push", "refund" -> Triple(tokens.neutralContainer, MaterialTheme.colorScheme.onSurface, "PUSH")
        "half_lost", "half_loss" -> Triple(tokens.warningContainer, tokens.warning, "HALF LOSS")
        "lost", "full_loss" -> Triple(tokens.lossContainer, tokens.loss, "FULL LOSS")
        "void" -> Triple(tokens.infoContainer, tokens.info, "VOID")
        "flagged" -> Triple(tokens.lossContainer, tokens.loss, "FLAGGED")
        "finished" -> Triple(tokens.neutralContainer, MaterialTheme.colorScheme.onSurface, "FT")
        "scheduled" -> Triple(tokens.winContainer, tokens.win, "OPEN")
        "locked" -> Triple(tokens.warningContainer, tokens.warning, "LOCKED")
        else -> Triple(tokens.infoContainer, tokens.info, "PENDING")
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsSoccer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
