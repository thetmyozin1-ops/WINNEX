package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserEntity
import com.example.ui.components.formatPoints
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.WinnexThemeTokens

@Composable
fun AdminUsersTab(
    adminId: String,
    users: List<UserEntity>,
    onToggleUserActive: (userId: String) -> Unit,
    onSetUserRole: (userId: String, newRole: String) -> Unit,
    onAdjustPoints: (userId: String, delta: Long, entryType: String, note: String) -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    var adjustTarget by remember { mutableStateOf<UserEntity?>(null) }
    var roleTarget by remember { mutableStateOf<UserEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "CLOUD MEMBERS",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.infoContainer,
                    border = BorderStroke(1.dp, tokens.info.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = tokens.info,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Members appear here automatically after signing in with Google on any phone. New accounts start at 0 pts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        items(users, key = { it.id }, contentType = { "admin_user_card" }) { user ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, tokens.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = user.username,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (user.role == "admin") tokens.infoContainer else tokens.neutralContainer,
                                ) {
                                    Text(
                                        text = user.role.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (user.role == "admin") tokens.info else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = "Virtual Points: ${formatPoints(user.pointBalance)} pts",
                                style = MonoNumericStyle.copy(fontSize = 13.sp),
                                color = tokens.oddsHighlight,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (user.isActive) "Active" else "Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (user.isActive) tokens.win else tokens.loss,
                            )
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = user.isActive,
                                enabled = user.id != adminId,
                                onCheckedChange = { onToggleUserActive(user.id) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { adjustTarget = user },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.oddsHighlightContainer,
                                contentColor = tokens.oddsHighlight,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_adjust_points_${user.id}"),
                        ) {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Adjust Pts", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { roleTarget = user },
                            enabled = user.id != adminId,
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_change_role_${user.id}"),
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (user.role == "admin") "Set Player" else "Make Admin", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    adjustTarget?.let { user ->
        AdjustPointsDialog(
            user = user,
            onDismiss = { adjustTarget = null },
            onConfirm = { delta, type, note ->
                onAdjustPoints(user.id, delta, type, note)
                adjustTarget = null
            },
        )
    }

    roleTarget?.let { user ->
        val nextRole = if (user.role == "admin") "player" else "admin"
        AlertDialog(
            onDismissRequest = { roleTarget = null },
            title = { Text("Change Role • ${user.username}") },
            text = {
                Text(
                    text = if (nextRole == "admin") {
                        "Grant admin privileges so this Google account can manage matches, odds, scores, and member points?"
                    } else {
                        "Demote this member back to Player access?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetUserRole(user.id, nextRole)
                        roleTarget = null
                    },
                ) {
                    Text(if (nextRole == "admin") "Grant Admin" else "Set Player")
                }
            },
            dismissButton = {
                TextButton(onClick = { roleTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdjustPointsDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onConfirm: (delta: Long, entryType: String, note: String) -> Unit,
) {
    var isGrant by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("5000") }
    var noteText by remember { mutableStateOf("") }

    val amount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val delta = if (isGrant) amount else -amount
    val entryType = if (isGrant) "admin_grant" else "admin_deduct"
    val valid = amount > 0L && (user.pointBalance + delta) >= 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Virtual Points • ${user.username}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current Balance: ${formatPoints(user.pointBalance)} pts",
                    style = MonoNumericStyle.copy(fontSize = 13.sp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isGrant,
                        onClick = { isGrant = true },
                        label = { Text("Add (+)") },
                    )
                    FilterChip(
                        selected = !isGrant,
                        onClick = { isGrant = false },
                        label = { Text("Deduct (-)") },
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                    label = { Text("Points Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Ref / Note") },
                    placeholder = { Text("e.g., Season refill #04") },
                    singleLine = true,
                )
                if (!isGrant && user.pointBalance - amount < 0L) {
                    Text(
                        text = "Cannot deduct below zero.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WinnexThemeTokens.colors.loss,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onConfirm(delta, entryType, noteText.trim()) },
            ) {
                Text(if (isGrant) "Grant +${formatPoints(amount)}" else "Deduct -${formatPoints(amount)}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
