package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DiningTable
import com.example.data.KitchenOrder
import com.example.data.RestaurantSettings
import com.example.data.TableStatus
import com.example.data.TableZone
import com.example.data.formatMoney
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.LiveSyncBadge
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.components.tableStatusColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloorScreen(
    settings: RestaurantSettings?,
    tables: List<DiningTable>,
    orders: List<KitchenOrder>,
    isWideScreen: Boolean,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    onAddTable: (String, TableZone, Int, String) -> Unit,
    onUpdateTableStatus: (DiningTable, TableStatus, String) -> Unit,
    onDeleteTable: (DiningTable) -> Unit,
    onStartOrderForTable: (DiningTable) -> Unit,
    onLoadStarterData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedZone by remember { mutableStateOf<TableZone?>(null) }
    var activeTable by remember { mutableStateOf<DiningTable?>(null) }

    val filteredTables = remember(tables, selectedZone) {
        if (selectedZone == null) tables else tables.filter { it.zoneEnum == selectedZone }
    }

    val openOrders = remember(orders) { orders.filter { !it.statusEnum.isTerminal } }
    val seatedTables = remember(tables) { tables.count { it.statusEnum == TableStatus.OCCUPIED } }
    val revenueCents = remember(orders) {
        orders.filter { it.statusEnum != com.example.data.OrderStatus.CANCELLED }.sumOf { it.totalCents }
    }
    val currency = settings?.currency ?: "$"
    val restaurantName = settings?.restaurantName ?: "TablePulse Bistro"

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isWideScreen) 3 else 2),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Hero banner
        item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(
                shape = MaterialTheme.shapes.large,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_bistro_1797804938271),
                        contentDescription = "$restaurantName dining floor",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x5514100D),
                                        Color(0xCC14100D),
                                        Color(0xEE14100D),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiveSyncBadge(
                                isLive = true,
                                label = if (settings?.serviceOpen != false) "LIVE SYNC" else "SERVICE PAUSED",
                                darkSurface = true,
                            )
                            Surface(
                                color = Color(0x33FAF5EE),
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = "${tables.size} TABLES",
                                    color = Color(0xFFFAF5EE),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = restaurantName,
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color(0xFFFAF5EE),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$seatedTables seated · ${openOrders.size} active kitchen tickets",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE0D5C8),
                            )
                        }
                    }
                }
            }
        }

        // Shift KPI strip
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricCard(
                    label = "Seated",
                    value = "$seatedTables/${tables.size}",
                    icon = Icons.Rounded.TableRestaurant,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    label = "Queue",
                    value = "${openOrders.size}",
                    icon = Icons.Rounded.ReceiptLong,
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    label = "Sales",
                    value = formatMoney(revenueCents, currency),
                    icon = Icons.Rounded.AttachMoney,
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1.25f),
                )
            }
        }

        // Zone Filter Chips
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedZone == null,
                        onClick = { selectedZone = null },
                        label = { Text("All Zones") },
                        modifier = Modifier.testTag("zone_chip_all"),
                    )
                }
                items(TableZone.entries) { zone ->
                    FilterChip(
                        selected = selectedZone == zone,
                        onClick = { selectedZone = if (selectedZone == zone) null else zone },
                        label = { Text(zone.label) },
                        modifier = Modifier.testTag("zone_chip_${zone.name.lowercase()}"),
                    )
                }
            }
        }

        if (filteredTables.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyWorkspaceCard(
                    title = if (tables.isEmpty()) "Set up your dining floor" else "No tables in this zone",
                    message = if (tables.isEmpty()) {
                        "Add tables manually with the + button or load our ready-to-explore bistro layout synced straight to Firestore."
                    } else {
                        "Select another section or add a new table to this zone."
                    },
                    icon = Icons.Rounded.TableRestaurant,
                    actionLabel = if (tables.isEmpty()) "Load Sample Restaurant" else null,
                    onAction = if (tables.isEmpty()) onLoadStarterData else null,
                )
            }
        } else {
            items(filteredTables, key = { it.id }) { table ->
                DiningTableCard(
                    table = table,
                    onClick = { activeTable = table },
                )
            }
        }
    }

    // Table detail sheet
    activeTable?.let { table ->
        val latestTable = tables.firstOrNull { it.id == table.id } ?: table
        TableDetailSheet(
            table = latestTable,
            onDismiss = { activeTable = null },
            onUpdateStatus = { nextStatus, guest ->
                onUpdateTableStatus(latestTable, nextStatus, guest)
                activeTable = null
            },
            onStartOrder = {
                activeTable = null
                onStartOrderForTable(latestTable)
            },
            onDelete = {
                onDeleteTable(latestTable)
                activeTable = null
            },
        )
    }

    if (showAddSheet) {
        AddTableSheet(
            onDismiss = onDismissAddSheet,
            onCreate = { code, zone, cap, notes ->
                onAddTable(code, zone, cap, notes)
                onDismissAddSheet()
            },
        )
    }
}

@Composable
private fun DiningTableCard(
    table: DiningTable,
    onClick: () -> Unit,
) {
    val colors = tableStatusColors(table.statusEnum)
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (table.statusEnum == TableStatus.OCCUPIED) colors.fg.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("table_card_${table.tableCode.lowercase()}"),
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
                Text(
                    text = table.tableCode,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StatusPill(label = table.statusEnum.label, colors = colors)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (table.currentGuest.isNotBlank()) table.currentGuest else table.zoneEnum.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (table.currentGuest.isNotBlank()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = "Seats",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${table.capacity}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (table.activeOrderCount > 0L) {
                        Text(
                            text = "${table.activeOrderCount} open",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (table.currentGuest.isNotBlank()) {
                        Text(
                            text = table.zoneEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TableDetailSheet(
    table: DiningTable,
    onDismiss: () -> Unit,
    onUpdateStatus: (TableStatus, String) -> Unit,
    onStartOrder: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var guestName by remember(table.id) { mutableStateOf(table.currentGuest) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Table ${table.tableCode}",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "${table.zoneEnum.label} · ${table.capacity} seats",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete table ${table.tableCode}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (table.notes.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = table.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            OutlinedTextField(
                value = guestName,
                onValueChange = { guestName = it.take(60) },
                label = { Text("Guest / Party Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "UPDATE STATUS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TableStatus.entries) { status ->
                    FilterChip(
                        selected = table.statusEnum == status,
                        onClick = { onUpdateStatus(status, guestName) },
                        label = { Text(status.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Close")
                }
                Button(
                    onClick = onStartOrder,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("start_order_for_table_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restaurant,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Order")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTableSheet(
    onDismiss: () -> Unit,
    onCreate: (String, TableZone, Int, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var code by remember { mutableStateOf("") }
    var zone by remember { mutableStateOf(TableZone.MAIN_HALL) }
    var capacityText by remember { mutableStateOf("4") }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = "Add Dining Table", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(16) },
                    label = { Text("Table Code (e.g. T-09)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("table_code_input"),
                )
                OutlinedTextField(
                    value = capacityText,
                    onValueChange = { capacityText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Seats") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.7f),
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TableZone.entries) { candidate ->
                    FilterChip(
                        selected = zone == candidate,
                        onClick = { zone = candidate },
                        label = { Text(candidate.label) },
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(200) },
                label = { Text("Section Note (Optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val cap = capacityText.toIntOrNull()?.coerceIn(1, 24) ?: 4
                    if (code.isNotBlank()) onCreate(code, zone, cap, notes)
                },
                enabled = code.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_table_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Table")
            }
        }
    }
}
