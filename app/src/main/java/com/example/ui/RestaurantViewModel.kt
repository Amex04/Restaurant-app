package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DiningTable
import com.example.data.KitchenOrder
import com.example.data.MenuCategory
import com.example.data.MenuItem
import com.example.data.OrderLineItem
import com.example.data.OrderStatus
import com.example.data.Reservation
import com.example.data.ReservationStatus
import com.example.data.RestaurantRepository
import com.example.data.RestaurantSettings
import com.example.data.TableStatus
import com.example.data.TableZone
import com.example.data.friendlyFirestoreErrorMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class RestaurantViewModel(
    private val repository: RestaurantRepository,
    val currentUserId: String,
) : ViewModel() {

    private val _lastSyncEpochMs = MutableStateFlow(System.currentTimeMillis())
    val lastSyncEpochMs: StateFlow<Long> = _lastSyncEpochMs.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val settingsState: StateFlow<UiState<RestaurantSettings?>> =
        repository.observeSettings(currentUserId)
            .toUiState("Unable to sync restaurant settings.")

    val tablesState: StateFlow<UiState<List<DiningTable>>> =
        repository.observeTables(currentUserId)
            .toUiState("Unable to sync floor tables.")

    val menuState: StateFlow<UiState<List<MenuItem>>> =
        repository.observeMenuItems(currentUserId)
            .toUiState("Unable to sync menu catalog.")

    val ordersState: StateFlow<UiState<List<KitchenOrder>>> =
        repository.observeOrders(currentUserId)
            .toUiState("Unable to sync kitchen orders.")

    val reservationsState: StateFlow<UiState<List<Reservation>>> =
        repository.observeReservations(currentUserId)
            .toUiState("Unable to sync reservations.")

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        this.onEach { _lastSyncEpochMs.value = System.currentTimeMillis() }
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(friendlyFirestoreErrorMessage(root, fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun runMutation(
        successMessage: String,
        action: suspend () -> Result<Unit>,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = action()
            _isBusy.value = false
            result
                .onSuccess { _statusMessage.value = successMessage }
                .onFailure { err ->
                    _statusMessage.value = friendlyFirestoreErrorMessage(err, "Sync action failed.")
                }
        }
    }

    fun saveSettings(
        restaurantName: String,
        currency: String,
        taxRatePercent: Double,
        serviceOpen: Boolean,
        isExisting: Boolean,
    ) = runMutation("Restaurant settings synced.") {
        repository.ensureOrSaveSettings(restaurantName, currency, taxRatePercent, serviceOpen, isExisting)
    }

    fun addTable(code: String, zone: TableZone, capacity: Int, notes: String) =
        runMutation("Table added to floor.") {
            repository.addTable(code, zone, capacity, notes)
        }

    fun updateTableStatus(
        table: DiningTable,
        nextStatus: TableStatus,
        guestName: String = if (nextStatus == TableStatus.AVAILABLE || nextStatus == TableStatus.CLEANING) "" else table.currentGuest,
    ) = runMutation("${table.tableCode} marked ${nextStatus.label}.") {
        repository.updateTableStatus(table.id, nextStatus, guestName, if (nextStatus == TableStatus.AVAILABLE) 0L else table.activeOrderCount)
    }

    fun deleteTable(table: DiningTable) =
        runMutation("${table.tableCode} removed.") {
            repository.deleteTable(table.id)
        }

    fun saveMenuItem(
        existingId: String?,
        name: String,
        category: MenuCategory,
        description: String,
        priceCents: Long,
        prepMinutes: Int,
        available: Boolean,
        imageKey: String,
        dietaryTags: List<String>,
    ) = runMutation(if (existingId.isNullOrBlank()) "Dish added to menu." else "Menu item updated.") {
        repository.saveMenuItem(
            existingId = existingId,
            name = name,
            category = category,
            description = description,
            priceCents = priceCents,
            prepMinutes = prepMinutes,
            available = available,
            imageKey = imageKey,
            dietaryTags = dietaryTags,
        )
    }

    fun toggleMenuAvailability(item: MenuItem, available: Boolean) =
        runMutation(if (available) "${item.name} back in stock." else "${item.name} marked 86'd.") {
            repository.toggleMenuAvailability(item.id, available)
        }

    fun deleteMenuItem(item: MenuItem) =
        runMutation("${item.name} removed from menu.") {
            repository.deleteMenuItem(item.id)
        }

    fun fireOrder(
        table: DiningTable?,
        customTableCode: String,
        guestName: String,
        items: List<OrderLineItem>,
        notes: String,
    ) {
        val currentOrders = (ordersState.value as? UiState.Success)?.data.orEmpty()
        val nextNumber = 101 + currentOrders.size
        val ticket = "ORD-$nextNumber"
        val taxRate = (settingsState.value as? UiState.Success)?.data?.taxRatePercent ?: 8.5
        runMutation("Ticket $ticket sent to kitchen.") {
            repository.createOrder(ticket, table, customTableCode, guestName, items, taxRate, notes)
        }
    }

    fun advanceOrderStatus(order: KitchenOrder, nextStatus: OrderStatus) {
        val tables = (tablesState.value as? UiState.Success)?.data.orEmpty()
        val linkedTable = tables.firstOrNull { it.id == order.tableId || it.tableCode == order.tableCode }
        runMutation("${order.ticketNumber} → ${nextStatus.label}") {
            repository.updateOrderStatus(order, nextStatus, linkedTable)
        }
    }

    fun addReservation(
        guestName: String,
        guestPhone: String,
        partySize: Int,
        slotTime: String,
        tableCode: String,
        notes: String,
    ) = runMutation("Reservation booked for $guestName.") {
        repository.addReservation(guestName, guestPhone, partySize, slotTime, tableCode, notes)
    }

    fun updateReservationStatus(reservation: Reservation, nextStatus: ReservationStatus) {
        val tables = (tablesState.value as? UiState.Success)?.data.orEmpty()
        val matchedTable = tables.firstOrNull {
            reservation.tableCode.isNotBlank() && it.tableCode.equals(reservation.tableCode, ignoreCase = true)
        }
        runMutation("${reservation.guestName} marked ${nextStatus.label}.") {
            repository.updateReservationStatus(reservation, nextStatus, matchedTable)
        }
    }

    fun loadStarterWorkspace() = runMutation("Sample restaurant workspace synced.") {
        repository.loadStarterWorkspace()
    }
}
