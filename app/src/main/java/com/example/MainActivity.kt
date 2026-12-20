package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.EventSeat
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutWithCleanup
import com.example.data.DiningTable
import com.example.data.RestaurantRepository
import com.example.ui.RestaurantViewModel
import com.example.ui.UiState
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.FloorScreen
import com.example.ui.screens.KitchenScreen
import com.example.ui.screens.MenuScreen
import com.example.ui.screens.SyncHubScreen
import com.example.ui.theme.TablePulseTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val fabDescription: String?,
) {
    FLOOR("Floor", Icons.Rounded.TableRestaurant, Icons.Outlined.TableRestaurant, "Add table"),
    KITCHEN("Kitchen", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "New order"),
    MENU("Menu", Icons.Rounded.RestaurantMenu, Icons.Outlined.RestaurantMenu, "Add dish"),
    BOOKINGS("Bookings", Icons.Rounded.EventSeat, Icons.Outlined.EventSeat, "Add booking"),
    SYNC("Sync", Icons.Rounded.CloudSync, Icons.Outlined.CloudSync, null),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TablePulseTheme {
                TablePulseRoot()
            }
        }
    }
}

@Composable
private fun TablePulseRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(activeUser.uid) {
            val vm: RestaurantViewModel = viewModel(
                key = activeUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        RestaurantViewModel(
                            repository = RestaurantRepository(db),
                            currentUserId = activeUser.uid,
                        )
                    }
                },
            )
            MainWorkspace(
                viewModel = vm,
                userDisplayName = activeUser.displayName ?: "",
                userEmail = activeUser.email ?: "",
            )
        }
    }
}

@Composable
private fun MainWorkspace(
    viewModel: RestaurantViewModel,
    userDisplayName: String,
    userEmail: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val tablesState by viewModel.tablesState.collectAsStateWithLifecycle()
    val menuState by viewModel.menuState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val reservationsState by viewModel.reservationsState.collectAsStateWithLifecycle()
    val lastSyncEpochMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.FLOOR) }
    var showAddTableSheet by remember { mutableStateOf(false) }
    var showOrderComposer by remember { mutableStateOf(false) }
    var preselectedTable by remember { mutableStateOf<DiningTable?>(null) }
    var showAddMenuSheet by remember { mutableStateOf(false) }
    var showAddBookingSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = currentTab != AppTab.FLOOR) {
        currentTab = AppTab.FLOOR
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val settings = (settingsState as? UiState.Success)?.data
    val tables = (tablesState as? UiState.Success)?.data.orEmpty()
    val menuItems = (menuState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val reservations = (reservationsState as? UiState.Success)?.data.orEmpty()
    val currency = settings?.currency ?: "$"
    val taxRate = settings?.taxRatePercent ?: 8.5

    val anyError = listOf(settingsState, tablesState, menuState, ordersState, reservationsState)
        .filterIsInstance<UiState.Error>()
        .firstOrNull()
    val isInitialLoading = tablesState is UiState.Loading && menuState is UiState.Loading && ordersState is UiState.Loading

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                val fabDesc = currentTab.fabDescription
                if (fabDesc != null) {
                    FloatingActionButton(
                        onClick = {
                            when (currentTab) {
                                AppTab.FLOOR -> showAddTableSheet = true
                                AppTab.KITCHEN -> {
                                    preselectedTable = null
                                    showOrderComposer = true
                                }
                                AppTab.MENU -> showAddMenuSheet = true
                                AppTab.BOOKINGS -> showAddBookingSheet = true
                                AppTab.SYNC -> Unit
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("primary_fab_${currentTab.name.lowercase()}"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = fabDesc)
                    }
                }
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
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
                        modifier = Modifier.safeDrawingPadding(),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when {
                        anyError != null && tables.isEmpty() && orders.isEmpty() && menuItems.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmptyWorkspaceCard(
                                    title = "Sync Connection Issue",
                                    message = anyError.message,
                                )
                            }
                        }
                        isInitialLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        else -> when (currentTab) {
                            AppTab.FLOOR -> FloorScreen(
                                settings = settings,
                                tables = tables,
                                orders = orders,
                                isWideScreen = isWide,
                                showAddSheet = showAddTableSheet,
                                onDismissAddSheet = { showAddTableSheet = false },
                                onAddTable = { code, zone, cap, notes -> viewModel.addTable(code, zone, cap, notes) },
                                onUpdateTableStatus = { tbl, status, guest -> viewModel.updateTableStatus(tbl, status, guest) },
                                onDeleteTable = { tbl -> viewModel.deleteTable(tbl) },
                                onStartOrderForTable = { tbl ->
                                    preselectedTable = tbl
                                    currentTab = AppTab.KITCHEN
                                    showOrderComposer = true
                                },
                                onLoadStarterData = { viewModel.loadStarterWorkspace() },
                            )
                            AppTab.KITCHEN -> KitchenScreen(
                                orders = orders,
                                tables = tables,
                                menuItems = menuItems,
                                currency = currency,
                                taxRatePercent = taxRate,
                                showOrderComposer = showOrderComposer,
                                preselectedTable = preselectedTable,
                                onDismissComposer = {
                                    showOrderComposer = false
                                    preselectedTable = null
                                },
                                onFireOrder = { tbl, custom, guest, lines, notes ->
                                    viewModel.fireOrder(tbl, custom, guest, lines, notes)
                                },
                                onAdvanceStatus = { ord, next -> viewModel.advanceOrderStatus(ord, next) },
                                onLoadStarterData = { viewModel.loadStarterWorkspace() },
                            )
                            AppTab.MENU -> MenuScreen(
                                menuItems = menuItems,
                                currency = currency,
                                showAddSheet = showAddMenuSheet,
                                onDismissAddSheet = { showAddMenuSheet = false },
                                onSaveMenuItem = { id, name, cat, desc, price, prep, avail, img, tags ->
                                    viewModel.saveMenuItem(id, name, cat, desc, price, prep, avail, img, tags)
                                },
                                onToggleAvailability = { item, avail -> viewModel.toggleMenuAvailability(item, avail) },
                                onDeleteMenuItem = { item -> viewModel.deleteMenuItem(item) },
                                onLoadStarterData = { viewModel.loadStarterWorkspace() },
                            )
                            AppTab.BOOKINGS -> BookingsScreen(
                                reservations = reservations,
                                tables = tables,
                                showAddSheet = showAddBookingSheet,
                                onDismissAddSheet = { showAddBookingSheet = false },
                                onAddReservation = { g, p, s, t, tbl, n -> viewModel.addReservation(g, p, s, t, tbl, n) },
                                onUpdateStatus = { r, st -> viewModel.updateReservationStatus(r, st) },
                                onLoadStarterData = { viewModel.loadStarterWorkspace() },
                            )
                            AppTab.SYNC -> SyncHubScreen(
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                settings = settings,
                                tableCount = tables.size,
                                orderCount = orders.size,
                                menuCount = menuItems.size,
                                reservationCount = reservations.size,
                                lastSyncEpochMs = lastSyncEpochMs,
                                onSaveSettings = { n, c, t, open, exists ->
                                    viewModel.saveSettings(n, c, t, open, exists)
                                },
                                onLoadStarterData = { viewModel.loadStarterWorkspace() },
                                onSignOut = {
                                    signOutWithCleanup(credentialManager = credentialManager, scope = scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
