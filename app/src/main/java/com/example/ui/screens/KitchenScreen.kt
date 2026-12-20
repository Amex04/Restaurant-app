package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DiningTable
import com.example.data.KitchenOrder
import com.example.data.MenuItem
import com.example.data.OrderLineItem
import com.example.data.OrderStatus
import com.example.data.elapsedMinutes
import com.example.data.formatElapsedLabel
import com.example.data.formatMoney
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.LiveSyncBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.orderStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun KitchenScreen(
    orders: List<KitchenOrder>,
    tables: List<DiningTable>,
    menuItems: List<MenuItem>,
    currency: String,
    taxRatePercent: Double,
    showOrderComposer: Boolean,
    preselectedTable: DiningTable?,
    onDismissComposer: () -> Unit,
    onFireOrder: (DiningTable?, String, String, List<OrderLineItem>, String) -> Unit,
    onAdvanceStatus: (KitchenOrder, OrderStatus) -> Unit,
    onLoadStarterData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    val filteredOrders = remember(orders, statusFilter) {
        if (statusFilter == null) orders else orders.filter { it.statusEnum == statusFilter }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Kitchen Display",
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        text = "${orders.count { !it.statusEnum.isTerminal }} active tickets synced live",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LiveSyncBadge(isLive = true, label = "KDS LIVE")
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${orders.size})") },
                    )
                }
                items(OrderStatus.entries) { status ->
                    val count = orders.count { it.statusEnum == status }
                    FilterChip(
                        selected = statusFilter == status,
                        onClick = { statusFilter = if (statusFilter == status) null else status },
                        label = { Text("${status.label} ($count)") },
                    )
                }
            }
        }

        if (filteredOrders.isEmpty()) {
            item {
                EmptyWorkspaceCard(
                    title = if (orders.isEmpty()) "Kitchen queue is clear" else "No tickets in this stage",
                    message = if (orders.isEmpty()) {
                        "Tap + to fire a new order straight to the kitchen display, or load the sample restaurant dataset."
                    } else {
                        "Switch filters to see tickets in other preparation stages."
                    },
                    icon = Icons.Rounded.ReceiptLong,
                    actionLabel = if (orders.isEmpty()) "Load Sample Restaurant" else null,
                    onAction = if (orders.isEmpty()) onLoadStarterData else null,
                )
            }
        } else {
            items(filteredOrders, key = { it.id }) { order ->
                OrderTicketCard(
                    order = order,
                    currency = currency,
                    onAdvance = { next -> onAdvanceStatus(order, next) },
                )
            }
        }
    }

    if (showOrderComposer) {
        NewOrderComposerSheet(
            tables = tables,
            menuItems = menuItems,
            currency = currency,
            taxRatePercent = taxRatePercent,
            preselectedTable = preselectedTable,
            onDismiss = onDismissComposer,
            onSubmit = { tbl, customCode, guest, lineItems, notes ->
                onFireOrder(tbl, customCode, guest, lineItems, notes)
                onDismissComposer()
            },
        )
    }
}

@Composable
private fun OrderTicketCard(
    order: KitchenOrder,
    currency: String,
    onAdvance: (OrderStatus) -> Unit,
) {
    val colors = orderStatusColors(order.statusEnum)
    val mins = elapsedMinutes(order.createdAt)
    val isUrgent = !order.statusEnum.isTerminal && mins >= 15L

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (isUrgent) 1.5.dp else 1.dp,
            color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.ticketNumber.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = order.tableCode,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Column {
                        Text(
                            text = order.ticketNumber,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        if (order.guestName.isNotBlank()) {
                            Text(
                                text = order.guestName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(label = order.statusEnum.label, colors = colors)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Elapsed time",
                            tint = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = formatElapsedLabel(order.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "${item.quantity}x",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = formatMoney(item.unitPriceCents * item.quantity, currency),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (order.notes.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Note: ${order.notes}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Total ${formatMoney(order.totalCents, currency)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                val nextStatus = order.statusEnum.nextStatus()
                val nextLabel = order.statusEnum.nextActionLabel()
                if (nextStatus != null && nextLabel != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onAdvance(OrderStatus.CANCELLED) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel order", modifier = Modifier.size(16.dp))
                        }
                        Button(
                            onClick = { onAdvance(nextStatus) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("advance_order_${order.ticketNumber.lowercase()}"),
                        ) {
                            Text(nextLabel)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (nextStatus == OrderStatus.SERVED) Icons.Rounded.CheckCircle else Icons.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewOrderComposerSheet(
    tables: List<DiningTable>,
    menuItems: List<MenuItem>,
    currency: String,
    taxRatePercent: Double,
    preselectedTable: DiningTable?,
    onDismiss: () -> Unit,
    onSubmit: (DiningTable?, String, String, List<OrderLineItem>, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTable by remember { mutableStateOf(preselectedTable ?: tables.firstOrNull()) }
    var customTableCode by remember { mutableStateOf(if (tables.isEmpty()) "TAKEOUT" else "") }
    var guestName by remember { mutableStateOf(preselectedTable?.currentGuest ?: "") }
    var notes by remember { mutableStateOf("") }
    val quantities = remember { mutableStateMapOf<String, Int>() }

    val availableMenu = remember(menuItems) { menuItems.filter { it.available } }
    val selectedLines = remember(quantities.toMap(), availableMenu) {
        availableMenu.mapNotNull { item ->
            val q = quantities[item.id] ?: 0
            if (q > 0) OrderLineItem(item.id, item.name, q.toLong(), item.priceCents) else null
        }
    }
    val subtotal = selectedLines.sumOf { it.unitPriceCents * it.quantity }
    val tax = (subtotal * (taxRatePercent / 100.0)).toLong()
    val total = subtotal + tax

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "Fire New Order", style = MaterialTheme.typography.headlineMedium)

            if (tables.isNotEmpty()) {
                Text(
                    text = "SELECT TABLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tables) { tbl ->
                        FilterChip(
                            selected = selectedTable?.id == tbl.id,
                            onClick = {
                                selectedTable = tbl
                                if (guestName.isBlank() && tbl.currentGuest.isNotBlank()) {
                                    guestName = tbl.currentGuest
                                }
                            },
                            label = { Text(tbl.tableCode) },
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = customTableCode,
                    onValueChange = { customTableCode = it.take(20) },
                    label = { Text("Table / Ticket Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = guestName,
                onValueChange = { guestName = it.take(60) },
                label = { Text("Guest Name (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "MENU ITEMS (IN STOCK)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (availableMenu.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No in-stock menu items yet. Add dishes in the Menu tab or load sample data in Sync.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableMenu.forEach { dish ->
                        val qty = quantities[dish.id] ?: 0
                        Surface(
                            color = if (qty > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dish.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatMoney(dish.priceCents, currency),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (qty > 0) quantities[dish.id] = qty - 1 },
                                        enabled = qty > 0,
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease ${dish.name}", modifier = Modifier.size(18.dp))
                                    }
                                    Text(
                                        text = "$qty",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        modifier = Modifier.width(20.dp),
                                    )
                                    IconButton(
                                        onClick = { quantities[dish.id] = (qty + 1).coerceAtMost(20) },
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase ${dish.name}", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(300) },
                label = { Text("Kitchen / Allergy Notes") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Total (incl. tax)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = formatMoney(total, currency),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Button(
                onClick = { onSubmit(selectedTable, customTableCode, guestName, selectedLines, notes) },
                enabled = selectedLines.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_order_button"),
            ) {
                Text("Send Ticket to Kitchen")
            }
        }
    }
}
