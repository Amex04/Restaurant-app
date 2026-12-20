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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DiningTable
import com.example.data.Reservation
import com.example.data.ReservationStatus
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.LiveSyncBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.reservationStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun BookingsScreen(
    reservations: List<Reservation>,
    tables: List<DiningTable>,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    onAddReservation: (String, String, Int, String, String, String) -> Unit,
    onUpdateStatus: (Reservation, ReservationStatus) -> Unit,
    onLoadStarterData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var statusFilter by remember { mutableStateOf<ReservationStatus?>(null) }
    val filtered = remember(reservations, statusFilter) {
        if (statusFilter == null) reservations else reservations.filter { it.statusEnum == statusFilter }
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
                    Text(text = "Bookings", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = "${reservations.count { it.statusEnum == ReservationStatus.UPCOMING }} upcoming tonight",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LiveSyncBadge(isLive = true, label = "HOST LIVE")
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${reservations.size})") },
                    )
                }
                items(listOf(ReservationStatus.UPCOMING, ReservationStatus.SEATED, ReservationStatus.COMPLETED, ReservationStatus.CANCELLED)) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyWorkspaceCard(
                    title = if (reservations.isEmpty()) "No reservations yet" else "No bookings here",
                    message = if (reservations.isEmpty()) {
                        "Book guests directly with the + button so host stands and floor staff stay synced in real time."
                    } else {
                        "Switch status filters to view other bookings."
                    },
                    icon = Icons.Rounded.EventSeat,
                    actionLabel = if (reservations.isEmpty()) "Load Sample Restaurant" else null,
                    onAction = if (reservations.isEmpty()) onLoadStarterData else null,
                )
            }
        } else {
            items(filtered, key = { it.id }) { res ->
                ReservationCard(
                    reservation = res,
                    onSeat = { onUpdateStatus(res, ReservationStatus.SEATED) },
                    onComplete = { onUpdateStatus(res, ReservationStatus.COMPLETED) },
                    onCancel = { onUpdateStatus(res, ReservationStatus.CANCELLED) },
                )
            }
        }
    }

    if (showAddSheet) {
        AddReservationSheet(
            tables = tables,
            onDismiss = onDismissAddSheet,
            onCreate = { guest, phone, size, slot, tblCode, notes ->
                onAddReservation(guest, phone, size, slot, tblCode, notes)
                onDismissAddSheet()
            },
        )
    }
}

@Composable
private fun ReservationCard(
    reservation: Reservation,
    onSeat: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = reservationStatusColors(reservation.statusEnum)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reservation_card_${reservation.guestName.lowercase().replace(" ", "_")}"),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = reservation.slotTime,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Column {
                        Text(
                            text = reservation.guestName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = "Party size", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${reservation.partySize} guests", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (reservation.tableCode.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Rounded.TableRestaurant, contentDescription = "Table", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(reservation.tableCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                StatusPill(label = reservation.statusEnum.label, colors = colors)
            }

            if (reservation.guestPhone.isNotBlank() || reservation.notes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (reservation.guestPhone.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.Phone, contentDescription = "Phone", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(reservation.guestPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (reservation.notes.isNotBlank()) {
                        Text(
                            text = reservation.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!reservation.statusEnum.isTerminal) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    if (reservation.statusEnum == ReservationStatus.UPCOMING) {
                        Button(
                            onClick = onSeat,
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Icon(Icons.Rounded.TableRestaurant, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Seat Party")
                        }
                    } else {
                        Button(
                            onClick = onComplete,
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Complete")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddReservationSheet(
    tables: List<DiningTable>,
    onDismiss: () -> Unit,
    onCreate: (String, String, Int, String, String, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var guestName by remember { mutableStateOf("") }
    var guestPhone by remember { mutableStateOf("") }
    var partySizeText by remember { mutableStateOf("2") }
    var slotTime by remember { mutableStateOf("19:30") }
    var tableCode by remember { mutableStateOf(tables.firstOrNull()?.tableCode ?: "") }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "New Reservation", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = guestName,
                onValueChange = { guestName = it.take(80) },
                label = { Text("Guest Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = slotTime,
                    onValueChange = { slotTime = it.take(40) },
                    label = { Text("Time (e.g. 19:30)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = partySizeText,
                    onValueChange = { partySizeText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Party Size") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                )
            }
            OutlinedTextField(
                value = guestPhone,
                onValueChange = { guestPhone = it.take(30) },
                label = { Text("Phone (Optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (tables.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tables) { tbl ->
                        FilterChip(
                            selected = tableCode.equals(tbl.tableCode, ignoreCase = true),
                            onClick = { tableCode = tbl.tableCode },
                            label = { Text(tbl.tableCode) },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(250) },
                label = { Text("Occasion / Seating Notes") },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val party = partySizeText.toIntOrNull()?.coerceIn(1, 30) ?: 2
                    onCreate(guestName, guestPhone, party, slotTime, tableCode, notes)
                },
                enabled = guestName.isNotBlank() && slotTime.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_reservation_button"),
            ) {
                Text("Confirm Booking")
            }
        }
    }
}
