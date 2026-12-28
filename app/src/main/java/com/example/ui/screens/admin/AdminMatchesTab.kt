package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MatchEntity
import com.example.domain.MarginGuardResult
import com.example.domain.Settlement
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.formatKickoffLocal
import com.example.ui.components.formatOdds
import com.example.ui.components.formatPoints
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens
import java.util.Calendar
import java.util.UUID

@Composable
fun AdminMatchesTab(
    matches: List<MatchEntity>,
    nowMs: Long,
    onCreateMatch: (MatchEntity) -> Unit,
    onDeleteMatch: (matchId: String) -> Unit,
    onUpdateOdds: (
        matchId: String,
        bodyLine: Double,
        mmLabel: String,
        homeOdds: Double,
        awayOdds: Double,
        ouLine: Double,
        overOdds: Double,
        underOdds: Double,
        baseMaxCap: Long,
    ) -> Unit,
    onSettleMatch: (matchId: String, homeScore: Int, awayScore: Int) -> Unit,
    onResettleMatch: (matchId: String, homeScore: Int, awayScore: Int, reason: String) -> Unit,
    onVoidMatch: (matchId: String, reason: String) -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var settlingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var resettlingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var voidingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var deletingMatch by remember { mutableStateOf<MatchEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "FIXTURES & ODDS ENGINE",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.oddsHighlight,
                        contentColor = tokens.onOddsHighlight,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_create_match_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Match", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        if (matches.isEmpty()) {
            item(contentType = "empty_state") {
                EmptyStateCard(
                    title = "No fixtures published yet",
                    message = "Tap New Match above to publish your first real fixture with Body lines and Over/Under odds.",
                )
            }
        } else {
            items(matches, key = { it.id }, contentType = { "admin_match_card" }) { match ->
                AdminMatchCard(
                    match = match,
                    onEditOdds = { editingMatch = match },
                    onSettle = { settlingMatch = match },
                    onResettle = { resettlingMatch = match },
                    onVoid = { voidingMatch = match },
                    onDelete = { deletingMatch = match },
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateMatchDialog(
            nowMs = nowMs,
            onDismiss = { showCreateDialog = false },
            onSave = {
                onCreateMatch(it)
                showCreateDialog = false
            },
        )
    }

    editingMatch?.let { match ->
        EditOddsDialog(
            match = match,
            onDismiss = { editingMatch = null },
            onSave = { body, mm, ho, ao, ou, oo, uo, cap ->
                onUpdateOdds(match.id, body, mm, ho, ao, ou, oo, uo, cap)
                editingMatch = null
            },
        )
    }

    settlingMatch?.let { match ->
        ScoreSettlementDialog(
            match = match,
            isResettle = false,
            onDismiss = { settlingMatch = null },
            onConfirm = { hs, ascore, _ ->
                onSettleMatch(match.id, hs, ascore)
                settlingMatch = null
            },
        )
    }

    resettlingMatch?.let { match ->
        ScoreSettlementDialog(
            match = match,
            isResettle = true,
            onDismiss = { resettlingMatch = null },
            onConfirm = { hs, ascore, reason ->
                onResettleMatch(match.id, hs, ascore, reason)
                resettlingMatch = null
            },
        )
    }

    voidingMatch?.let { match ->
        VoidMatchDialog(
            match = match,
            onDismiss = { voidingMatch = null },
            onConfirm = { reason ->
                onVoidMatch(match.id, reason)
                voidingMatch = null
            },
        )
    }

    deletingMatch?.let { match ->
        AlertDialog(
            onDismissRequest = { deletingMatch = null },
            title = { Text("Delete Match") },
            text = {
                Text(
                    text = "Remove ${match.homeTeam} vs ${match.awayTeam}? Deletion is only allowed if no player slips are locked on this match.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.loss),
                    onClick = {
                        onDeleteMatch(match.id)
                        deletingMatch = null
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMatch = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdminMatchCard(
    match: MatchEntity,
    onEditOdds: () -> Unit,
    onSettle: () -> Unit,
    onResettle: () -> Unit,
    onVoid: () -> Unit,
    onDelete: () -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    val bodyGuard = remember(match.homeOdds, match.awayOdds) {
        Settlement.computeMarginGuard(match.homeOdds, match.awayOdds, "Body")
    }
    val ouGuard = remember(match.overOdds, match.underOdds) {
        Settlement.computeMarginGuard(match.overOdds, match.underOdds, "O/U")
    }
    val headerText = remember(match.league, match.kickoffAt) {
        "${match.league} • ${formatKickoffLocal(match.kickoffAt)}"
    }
    val bodyLineSummary = remember(match.bodyLine, match.mmOddsLabel, match.homeOdds, match.awayOdds) {
        "Body ${Settlement.formatLine(match.bodyLine)} (MM ${match.mmOddsLabel}) • H ${formatOdds(match.homeOdds)} / A ${formatOdds(match.awayOdds)}"
    }
    val ouLineSummary = remember(match.ouLine, match.overOdds, match.underOdds, match.baseMaxCap) {
        "O/U ${Settlement.formatUnsignedLine(match.ouLine)} • O ${formatOdds(match.overOdds)} / U ${formatOdds(match.underOdds)} • Cap ${formatPoints(match.baseMaxCap)}"
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tokens.cardBorder),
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
                    text = headerText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutcomeBadge(status = match.status)
                if (match.status == "scheduled") {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("admin_delete_${match.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete match",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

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
                if (match.status == "finished" && match.homeScore != null && match.awayScore != null) {
                    Text(
                        text = "${match.homeScore}-${match.awayScore} (v${match.settlementVersion})",
                        style = MonoNumericStyle.copy(fontSize = 14.sp),
                        color = tokens.oddsHighlight,
                    )
                }
            }

            Text(
                text = bodyLineSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = ouLineSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MarginChip(guard = bodyGuard, modifier = Modifier.weight(1f))
                MarginChip(guard = ouGuard, modifier = Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (match.status == "scheduled") {
                    OutlinedButton(
                        onClick = onEditOdds,
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_edit_odds_${match.id}"),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Odds", maxLines = 1)
                    }
                    Button(
                        onClick = onSettle,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.oddsHighlight,
                            contentColor = tokens.onOddsHighlight,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_settle_${match.id}"),
                    ) {
                        Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Settle", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onVoid,
                        border = BorderStroke(1.dp, tokens.loss.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_void_${match.id}"),
                    ) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = null,
                            tint = tokens.loss,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Void", color = tokens.loss, maxLines = 1)
                    }
                } else {
                    OutlinedButton(
                        onClick = onResettle,
                        border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_resettle_${match.id}"),
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = tokens.warning,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_resettle_match), color = tokens.warning, maxLines = 1)
                    }
                    if (match.status == "finished") {
                        OutlinedButton(
                            onClick = onVoid,
                            border = BorderStroke(1.dp, tokens.loss.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.action_void_match), color = tokens.loss, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarginChip(guard: MarginGuardResult, modifier: Modifier = Modifier) {
    val tokens = WinnexThemeTokens.colors
    val bg = when {
        guard.isNegativeMargin -> tokens.lossContainer
        guard.isHighRisk -> tokens.warningContainer
        else -> tokens.winContainer
    }
    val fg = when {
        guard.isNegativeMargin -> tokens.loss
        guard.isHighRisk -> tokens.warning
        else -> tokens.win
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (guard.isHighRisk) Icons.Rounded.Warning else Icons.Rounded.Shield,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = guard.message,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreateMatchDialog(
    nowMs: Long,
    onDismiss: () -> Unit,
    onSave: (MatchEntity) -> Unit,
) {
    val context = LocalContext.current
    val initialKickoff = remember(nowMs) {
        val threeHours = nowMs + 3L * 60L * 60L * 1000L
        val fifteenMin = 15L * 60L * 1000L
        ((threeHours + fifteenMin - 1) / fifteenMin) * fifteenMin
    }
    var league by remember { mutableStateOf("Premier League") }
    var homeTeam by remember { mutableStateOf("") }
    var awayTeam by remember { mutableStateOf("") }
    var kickoffAtMs by remember { mutableLongStateOf(initialKickoff) }
    var bodyLine by remember { mutableStateOf("-0.75") }
    var mmLabel by remember { mutableStateOf("1-80") }
    var homeOdds by remember { mutableStateOf("1.92") }
    var awayOdds by remember { mutableStateOf("1.90") }
    var ouLine by remember { mutableStateOf("2.5") }
    var overOdds by remember { mutableStateOf("1.90") }
    var underOdds by remember { mutableStateOf("1.92") }
    var baseCap by remember { mutableStateOf("25000") }

    val hOdds = homeOdds.toDoubleOrNull() ?: 0.0
    val aOdds = awayOdds.toDoubleOrNull() ?: 0.0
    val oOdds = overOdds.toDoubleOrNull() ?: 0.0
    val uOdds = underOdds.toDoubleOrNull() ?: 0.0
    val bodyGuard = Settlement.computeMarginGuard(hOdds, aOdds, "Body")
    val ouGuard = Settlement.computeMarginGuard(oOdds, uOdds, "O/U")
    val mmValid = Settlement.isValidMyanmarOddsLabel(mmLabel)
    val kickoffInFuture = kickoffAtMs > System.currentTimeMillis()
    val canSave = homeTeam.isNotBlank() && awayTeam.isNotBlank() &&
        !bodyGuard.isNegativeMargin && !ouGuard.isNegativeMargin && mmValid && kickoffInFuture

    val pickKickoffDateTime = {
        val cal = Calendar.getInstance().apply { timeInMillis = kickoffAtMs }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val timeCal = Calendar.getInstance().apply {
                    timeInMillis = kickoffAtMs
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        timeCal.set(Calendar.HOUR_OF_DAY, hour)
                        timeCal.set(Calendar.MINUTE, minute)
                        timeCal.set(Calendar.SECOND, 0)
                        timeCal.set(Calendar.MILLISECOND, 0)
                        kickoffAtMs = timeCal.timeInMillis
                    },
                    timeCal.get(Calendar.HOUR_OF_DAY),
                    timeCal.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Match & Odds") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = league, onValueChange = { league = it }, label = { Text("League") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = homeTeam, onValueChange = { homeTeam = it }, label = { Text("Home") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = awayTeam, onValueChange = { awayTeam = it }, label = { Text("Away") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = pickKickoffDateTime,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pick_kickoff_button"),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Kickoff: ${formatKickoffLocal(kickoffAtMs)}", maxLines = 1)
                }
                if (!kickoffInFuture) {
                    Text(
                        text = "Kickoff time must be in the future.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WinnexThemeTokens.colors.loss,
                    )
                }
                OutlinedTextField(
                    value = baseCap,
                    onValueChange = { baseCap = it.filter { c -> c.isDigit() } },
                    label = { Text("Base Max Cap (pts)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bodyLine, onValueChange = { bodyLine = it }, label = { Text("Body (-2..+1)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = mmLabel, onValueChange = { mmLabel = it }, label = { Text("MM Tag (2-80)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = homeOdds, onValueChange = { homeOdds = it }, label = { Text("Home Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = awayOdds, onValueChange = { awayOdds = it }, label = { Text("Away Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                MarginChip(guard = bodyGuard, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ouLine, onValueChange = { ouLine = it }, label = { Text("O/U Line") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = overOdds, onValueChange = { overOdds = it }, label = { Text("Over Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = underOdds, onValueChange = { underOdds = it }, label = { Text("Under Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                MarginChip(guard = ouGuard, modifier = Modifier.fillMaxWidth())
                if (!mmValid) {
                    Text(
                        text = "MM tag format: e.g. 2-80, 1+50, or 0-90",
                        style = MaterialTheme.typography.bodySmall,
                        color = WinnexThemeTokens.colors.loss,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    onSave(
                        MatchEntity(
                            id = "m_${UUID.randomUUID().toString().take(8)}",
                            league = league.trim().ifEmpty { "Club League" },
                            homeTeam = homeTeam.trim(),
                            awayTeam = awayTeam.trim(),
                            kickoffAt = kickoffAtMs,
                            status = "scheduled",
                            bodyLine = bodyLine.toDoubleOrNull() ?: 0.0,
                            mmOddsLabel = mmLabel.trim(),
                            ouLine = ouLine.toDoubleOrNull() ?: 2.5,
                            overOdds = oOdds,
                            underOdds = uOdds,
                            homeOdds = hOdds,
                            awayOdds = aOdds,
                            baseMaxCap = (baseCap.toLongOrNull() ?: 25_000L).coerceAtLeast(Settlement.MIN_DYNAMIC_CAP),
                            createdAt = nowMs,
                        ),
                    )
                },
            ) { Text("Publish") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun EditOddsDialog(
    match: MatchEntity,
    onDismiss: () -> Unit,
    onSave: (Double, String, Double, Double, Double, Double, Double, Long) -> Unit,
) {
    var bodyLine by remember { mutableStateOf(match.bodyLine.toString()) }
    var mmLabel by remember { mutableStateOf(match.mmOddsLabel) }
    var homeOdds by remember { mutableStateOf(match.homeOdds.toString()) }
    var awayOdds by remember { mutableStateOf(match.awayOdds.toString()) }
    var ouLine by remember { mutableStateOf(match.ouLine.toString()) }
    var overOdds by remember { mutableStateOf(match.overOdds.toString()) }
    var underOdds by remember { mutableStateOf(match.underOdds.toString()) }
    var baseCap by remember { mutableStateOf(match.baseMaxCap.toString()) }

    val hOdds = homeOdds.toDoubleOrNull() ?: 0.0
    val aOdds = awayOdds.toDoubleOrNull() ?: 0.0
    val oOdds = overOdds.toDoubleOrNull() ?: 0.0
    val uOdds = underOdds.toDoubleOrNull() ?: 0.0
    val bodyGuard = Settlement.computeMarginGuard(hOdds, aOdds, "Body")
    val ouGuard = Settlement.computeMarginGuard(oOdds, uOdds, "O/U")
    val mmValid = Settlement.isValidMyanmarOddsLabel(mmLabel)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Odds • ${match.homeTeam} vs ${match.awayTeam}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Already-locked player slips keep their original odds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bodyLine, onValueChange = { bodyLine = it }, label = { Text("Body Line") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = mmLabel, onValueChange = { mmLabel = it }, label = { Text("MM Tag") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = homeOdds, onValueChange = { homeOdds = it }, label = { Text("Home Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = awayOdds, onValueChange = { awayOdds = it }, label = { Text("Away Odds") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                MarginChip(guard = bodyGuard, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ouLine, onValueChange = { ouLine = it }, label = { Text("O/U") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = overOdds, onValueChange = { overOdds = it }, label = { Text("Over") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = underOdds, onValueChange = { underOdds = it }, label = { Text("Under") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                MarginChip(guard = ouGuard, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = baseCap,
                    onValueChange = { baseCap = it.filter { c -> c.isDigit() } },
                    label = { Text("Base Max Cap") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !bodyGuard.isNegativeMargin && !ouGuard.isNegativeMargin && mmValid,
                onClick = {
                    onSave(
                        bodyLine.toDoubleOrNull() ?: match.bodyLine,
                        mmLabel.trim(),
                        hOdds,
                        aOdds,
                        ouLine.toDoubleOrNull() ?: match.ouLine,
                        oOdds,
                        uOdds,
                        (baseCap.toLongOrNull() ?: match.baseMaxCap).coerceAtLeast(Settlement.MIN_DYNAMIC_CAP),
                    )
                },
            ) { Text("Save Odds") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ScoreSettlementDialog(
    match: MatchEntity,
    isResettle: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (homeScore: Int, awayScore: Int, reason: String) -> Unit,
) {
    var homeScore by remember { mutableStateOf((match.homeScore ?: 0).toString()) }
    var awayScore by remember { mutableStateOf((match.awayScore ?: 0).toString()) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isResettle) "Re-settle Score (v${match.settlementVersion + 1})" else "Settle 90' Final Score")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${match.homeTeam} vs ${match.awayTeam}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = homeScore,
                        onValueChange = { homeScore = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(match.homeTeam) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = awayScore,
                        onValueChange = { awayScore = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(match.awayTeam) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (isResettle) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Audit Reason (required)") },
                        placeholder = { Text("e.g., Official score correction") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isResettle) {
                        "Computes delta vs previous payouts and posts compensating adjustment ledger rows."
                    } else {
                        "Auto-settles Body, O/U, and completed Mix slips inside one atomic transaction."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isResettle || reason.trim().isNotEmpty(),
                onClick = {
                    onConfirm(
                        homeScore.toIntOrNull() ?: 0,
                        awayScore.toIntOrNull() ?: 0,
                        reason.trim(),
                    )
                },
            ) {
                Text(if (isResettle) "Apply Re-settle" else "Confirm FT")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun VoidMatchDialog(
    match: MatchEntity,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit,
) {
    var reason by remember { mutableStateOf("Match postponed / abandoned") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_void_match)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${match.homeTeam} vs ${match.awayTeam}: refunds single Body/O/U entries and treats voided Mix legs as 1.0x push.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Void Reason") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = WinnexThemeTokens.colors.loss),
                onClick = { onConfirm(reason.trim()) },
            ) {
                Text("Void & Refund")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
