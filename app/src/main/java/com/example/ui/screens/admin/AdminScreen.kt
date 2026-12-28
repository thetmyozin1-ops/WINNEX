package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AdminAuditLogEntity
import com.example.data.MatchEntity
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.example.ui.theme.WinnexThemeTokens

@Composable
fun AdminScreen(
    adminId: String,
    users: List<UserEntity>,
    matches: List<MatchEntity>,
    slips: List<SlipWithLegs>,
    auditLogs: List<AdminAuditLogEntity>,
    nowMs: Long,
    onCreateUser: (username: String, password: String, role: String, initialPoints: Long) -> Unit,
    onResetPassword: (userId: String, newPassword: String) -> Unit,
    onToggleUserActive: (userId: String) -> Unit,
    onAdjustPoints: (userId: String, delta: Long, entryType: String, note: String) -> Unit,
    onCreateMatch: (MatchEntity) -> Unit,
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
    modifier: Modifier = Modifier,
) {
    val tokens = WinnexThemeTokens.colors
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = "ADMIN CONTROL PANEL",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Virtual club points, odds margin guard, voids & audit logs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = tokens.oddsHighlight,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Overview", maxLines = 1) },
                modifier = Modifier.testTag("admin_tab_overview"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Matches (${matches.size})", maxLines = 1) },
                modifier = Modifier.testTag("admin_tab_matches"),
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Members (${users.size})", maxLines = 1) },
                modifier = Modifier.testTag("admin_tab_users"),
            )
        }

        when (selectedTab) {
            0 -> AdminOverviewTab(
                users = users,
                matches = matches,
                slips = slips,
                auditLogs = auditLogs,
            )
            1 -> AdminMatchesTab(
                matches = matches,
                nowMs = nowMs,
                onCreateMatch = onCreateMatch,
                onUpdateOdds = onUpdateOdds,
                onSettleMatch = onSettleMatch,
                onResettleMatch = onResettleMatch,
                onVoidMatch = onVoidMatch,
            )
            else -> AdminUsersTab(
                adminId = adminId,
                users = users,
                onCreateUser = onCreateUser,
                onResetPassword = onResetPassword,
                onToggleUserActive = onToggleUserActive,
                onAdjustPoints = onAdjustPoints,
            )
        }
    }
}
