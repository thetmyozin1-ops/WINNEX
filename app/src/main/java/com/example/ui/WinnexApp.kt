package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.ThemeSwitcherButton
import com.example.ui.components.VirtualPointsPill
import com.example.ui.components.WinnexWordmark
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PickSlipSheet
import com.example.ui.screens.PlayerHistoryScreen
import com.example.ui.screens.PlayerMatchesScreen
import com.example.ui.screens.VirtualPointsInfoSheet
import com.example.ui.screens.admin.AdminScreen
import com.example.ui.theme.WinnexTheme
import com.example.ui.theme.WinnexThemeTokens

enum class WinnexTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    MATCHES("matches", R.string.nav_matches, Icons.Rounded.SportsSoccer, Icons.Outlined.SportsSoccer),
    HISTORY("history", R.string.nav_history, Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    ADMIN("admin", R.string.nav_admin, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings),
}

@Composable
fun WinnexApp(
    viewModel: WinnexViewModel = viewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isReady by viewModel.isReady.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var lastToastIsError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { event ->
            lastToastIsError = event.isError
            snackbarHostState.showSnackbar(
                message = event.message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    WinnexTheme(themeMode = themeMode) {
        val tokens = WinnexThemeTokens.colors

        if (!isReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = tokens.oddsHighlight)
            }
            return@WinnexTheme
        }

        val activeUser = currentUser
        if (activeUser == null) {
            val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
            val authError by viewModel.authError.collectAsStateWithLifecycle()
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (lastToastIsError) tokens.lossContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (lastToastIsError) tokens.loss else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            ) { innerPadding ->
                LoginScreen(
                    themeMode = themeMode,
                    isLoading = isAuthLoading,
                    errorMessage = authError,
                    onSelectTheme = viewModel::setTheme,
                    onLogin = viewModel::login,
                    modifier = Modifier.padding(innerPadding),
                )
            }
            return@WinnexTheme
        }

        val isAdmin = activeUser.role == "admin"
        val availableTabs = remember(isAdmin) {
            if (isAdmin) {
                listOf(WinnexTab.ADMIN, WinnexTab.MATCHES, WinnexTab.HISTORY)
            } else {
                listOf(WinnexTab.MATCHES, WinnexTab.HISTORY)
            }
        }
        val homeTab = availableTabs.first()
        var currentTab by rememberSaveable(activeUser.id) { mutableStateOf(homeTab) }
        var showSlipSheet by rememberSaveable { mutableStateOf(false) }
        var showPointsInfo by rememberSaveable { mutableStateOf(false) }

        val openSlip = remember { { showSlipSheet = true } }
        val closeSlip = remember { { showSlipSheet = false } }
        val openPointsInfo = remember { { showPointsInfo = true } }
        val closePointsInfo = remember { { showPointsInfo = false } }

        if (currentTab !in availableTabs) {
            currentTab = homeTab
        }

        BackHandler(enabled = currentTab != homeTab) {
            currentTab = homeTab
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 700.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                WinnexWordmark(emblemSize = 26.dp, fontSize = 22.sp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (!isAdmin) {
                                        VirtualPointsPill(
                                            points = activeUser.pointBalance,
                                            onClick = openPointsInfo,
                                        )
                                    }
                                    ThemeSwitcherButton(
                                        currentTheme = themeMode,
                                        onSelectTheme = viewModel::setTheme,
                                    )
                                    IconButton(
                                        onClick = viewModel::logout,
                                        modifier = Modifier.testTag("logout_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = stringResource(R.string.action_logout),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = tokens.cardBorder)
                        }
                    }
                },
                bottomBar = {
                    if (!isWide) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            availableTabs.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = tokens.oddsHighlight,
                                        selectedTextColor = tokens.oddsHighlight,
                                        indicatorColor = tokens.oddsHighlightContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}"),
                                )
                            }
                        }
                    }
                },
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (lastToastIsError) tokens.lossContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (lastToastIsError) tokens.loss else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (isWide) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            availableTabs.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = tokens.oddsHighlight,
                                        selectedTextColor = tokens.oddsHighlight,
                                        indicatorColor = tokens.oddsHighlightContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("rail_${tab.route}"),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        when (currentTab) {
                            WinnexTab.MATCHES -> MatchesTabRoute(
                                viewModel = viewModel,
                                onOpenSlip = openSlip,
                            )
                            WinnexTab.HISTORY -> HistoryTabRoute(
                                viewModel = viewModel,
                                onOpenPointsInfo = openPointsInfo,
                            )
                            WinnexTab.ADMIN -> AdminTabRoute(
                                adminId = activeUser.id,
                                viewModel = viewModel,
                            )
                        }
                    }
                }
            }
        }

        if (showSlipSheet) {
            PickSlipSheetRoute(
                viewModel = viewModel,
                userBalance = activeUser.pointBalance,
                onDismiss = closeSlip,
            )
        }

        if (showPointsInfo) {
            VirtualPointsInfoSheet(
                user = activeUser,
                onDismiss = closePointsInfo,
            )
        }
    }
}

@Composable
private fun MatchesTabRoute(
    viewModel: WinnexViewModel,
    onOpenSlip: () -> Unit,
) {
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val slipSelections by viewModel.slipSelections.collectAsStateWithLifecycle()
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
    PlayerMatchesScreen(
        matches = matches,
        slipSelections = slipSelections,
        nowMs = nowMs,
        onToggleSelection = viewModel::toggleSelection,
        onOpenSlip = onOpenSlip,
    )
}

@Composable
private fun HistoryTabRoute(
    viewModel: WinnexViewModel,
    onOpenPointsInfo: () -> Unit,
) {
    val userSlips by viewModel.userSlips.collectAsStateWithLifecycle()
    val userLedger by viewModel.userLedger.collectAsStateWithLifecycle()
    PlayerHistoryScreen(
        slips = userSlips,
        ledger = userLedger,
        onOpenPointsInfo = onOpenPointsInfo,
    )
}

@Composable
private fun AdminTabRoute(
    adminId: String,
    viewModel: WinnexViewModel,
) {
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val allSlips by viewModel.allSlips.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
    AdminScreen(
        adminId = adminId,
        users = allUsers,
        matches = matches,
        slips = allSlips,
        auditLogs = auditLogs,
        nowMs = nowMs,
        onCreateUser = viewModel::createUser,
        onResetPassword = viewModel::resetPassword,
        onToggleUserActive = viewModel::toggleUserActive,
        onAdjustPoints = viewModel::adjustPoints,
        onCreateMatch = viewModel::createMatch,
        onUpdateOdds = viewModel::updateOdds,
        onSettleMatch = viewModel::settleMatch,
        onResettleMatch = viewModel::resettleMatch,
        onVoidMatch = viewModel::voidMatch,
    )
}

@Composable
private fun PickSlipSheetRoute(
    viewModel: WinnexViewModel,
    userBalance: Long,
    onDismiss: () -> Unit,
) {
    val slipSelections by viewModel.slipSelections.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()

    LaunchedEffect(slipSelections.isEmpty()) {
        if (slipSelections.isEmpty()) onDismiss()
    }
    if (slipSelections.isEmpty()) return

    val selectionsList = remember(slipSelections) { slipSelections.values.toList() }
    val matchesById = remember(matches) { matches.associateBy { it.id } }

    PickSlipSheet(
        selections = selectionsList,
        matchesById = matchesById,
        userBalance = userBalance,
        onRemoveLeg = viewModel::removeSelection,
        onClearAll = {
            viewModel.clearSlip()
            onDismiss()
        },
        onSubmit = { stake ->
            viewModel.submitSlip(stake, onSuccess = onDismiss)
        },
        onDismiss = onDismiss,
    )
}
