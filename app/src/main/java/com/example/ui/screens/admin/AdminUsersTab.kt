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
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PersonAdd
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    onCreateUser: (username: String, password: String, role: String, initialPoints: Long) -> Unit,
    onResetPassword: (userId: String, newPassword: String) -> Unit,
    onToggleUserActive: (userId: String) -> Unit,
    onAdjustPoints: (userId: String, delta: Long, entryType: String, note: String) -> Unit,
) {
    val tokens = WinnexThemeTokens.colors
    var showCreateUser by remember { mutableStateOf(false) }
    var adjustTarget by remember { mutableStateOf<UserEntity?>(null) }
    var resetTarget by remember { mutableStateOf<UserEntity?>(null) }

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
                    text = "PRIVATE MEMBERS",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(
                    onClick = { showCreateUser = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.oddsHighlight,
                        contentColor = tokens.onOddsHighlight,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_create_user_button"),
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Member", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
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
                                .testTag("admin_adjust_points_${user.username}"),
                        ) {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Adjust Pts", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { resetTarget = user },
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_reset_pass_${user.username}"),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Pass", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showCreateUser) {
        CreateUserDialog(
            onDismiss = { showCreateUser = false },
            onCreate = { u, p, r, pts ->
                onCreateUser(u, p, r, pts)
                showCreateUser = false
            },
        )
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

    resetTarget?.let { user ->
        ResetPasswordDialog(
            user = user,
            onDismiss = { resetTarget = null },
            onConfirm = { newPass ->
                onResetPassword(user.id, newPass)
                resetTarget = null
            },
        )
    }
}

@Composable
private fun CreateUserDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Long) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("player") }
    var initialPoints by remember { mutableStateOf("10000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Private Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (min 3 chars)") }, singleLine = true)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = initialPoints,
                    onValueChange = { initialPoints = it.filter { c -> c.isDigit() } },
                    label = { Text("Opening Virtual Points") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = role == "player",
                        onClick = { role = "player" },
                        label = { Text("Player") },
                    )
                    FilterChip(
                        selected = role == "admin",
                        onClick = { role = "admin" },
                        label = { Text("Admin") },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = username.trim().length >= 3 && password.length >= 6,
                onClick = {
                    onCreate(username, password, role, initialPoints.toLongOrNull() ?: 0L)
                },
            ) { Text("Create Account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

@Composable
private fun ResetPasswordDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var newPassword by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Password • ${user.username}") },
        text = {
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                label = { Text("New Password (min 6 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                enabled = newPassword.length >= 6,
                onClick = { onConfirm(newPassword) },
            ) { Text("Save Password") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
