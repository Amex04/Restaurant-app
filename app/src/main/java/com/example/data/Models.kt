package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import kotlin.math.abs

enum class TableZone(val label: String) {
    MAIN_HALL("Main Hall"),
    PATIO("Patio"),
    BAR("Bar"),
    VIP("VIP Room");

    companion object {
        fun fromRaw(raw: String): TableZone =
            entries.firstOrNull { it.name == raw } ?: MAIN_HALL
    }
}

enum class TableStatus(val label: String) {
    AVAILABLE("Available"),
    OCCUPIED("Occupied"),
    RESERVED("Reserved"),
    CLEANING("Cleaning");

    companion object {
        fun fromRaw(raw: String): TableStatus =
            entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class MenuCategory(val label: String) {
    STARTERS("Starters"),
    MAINS("Mains"),
    PASTA("Pasta"),
    DESSERTS("Desserts"),
    DRINKS("Drinks");

    companion object {
        fun fromRaw(raw: String): MenuCategory =
            entries.firstOrNull { it.name == raw } ?: MAINS
    }
}

enum class OrderStatus(val label: String, val isTerminal: Boolean) {
    NEW("New", false),
    PREPARING("Preparing", false),
    READY("Ready", false),
    SERVED("Served", true),
    CANCELLED("Cancelled", true);

    fun nextActionLabel(): String? = when (this) {
        NEW -> "Start Prep"
        PREPARING -> "Mark Ready"
        READY -> "Serve"
        SERVED, CANCELLED -> null
    }

    fun nextStatus(): OrderStatus? = when (this) {
        NEW -> PREPARING
        PREPARING -> READY
        READY -> SERVED
        SERVED, CANCELLED -> null
    }

    companion object {
        fun fromRaw(raw: String): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class ReservationStatus(val label: String, val isTerminal: Boolean) {
    UPCOMING("Upcoming", false),
    SEATED("Seated", false),
    COMPLETED("Completed", true),
    CANCELLED("Cancelled", true),
    NO_SHOW("No-Show", true);

    companion object {
        fun fromRaw(raw: String): ReservationStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

@Keep
@IgnoreExtraProperties
data class RestaurantSettings(
    val ownerId: String = "",
    val restaurantName: String = "Osteria Solis",
    val currency: String = "$",
    val taxRatePercent: Double = 8.5,
    val serviceOpen: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DiningTable(
    @DocumentId val id: String = "",
    val tableCode: String = "",
    val zone: String = TableZone.MAIN_HALL.name,
    val capacity: Long = 4L,
    val status: String = TableStatus.AVAILABLE.name,
    val currentGuest: String = "",
    val activeOrderCount: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val zoneEnum: TableZone get() = TableZone.fromRaw(zone)
    val statusEnum: TableStatus get() = TableStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class MenuItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = MenuCategory.MAINS.name,
    val description: String = "",
    val priceCents: Long = 0L,
    val prepMinutes: Long = 15L,
    val available: Boolean = true,
    val imageKey: String = "none",
    val dietaryTags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val categoryEnum: MenuCategory get() = MenuCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val itemId: String = "",
    val name: String = "",
    val quantity: Long = 1L,
    val unitPriceCents: Long = 0L,
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "name" to name,
        "quantity" to quantity,
        "unitPriceCents" to unitPriceCents,
    )
}

@Keep
@IgnoreExtraProperties
data class KitchenOrder(
    @DocumentId val id: String = "",
    val ticketNumber: String = "",
    val tableId: String = "",
    val tableCode: String = "",
    val guestName: String = "",
    val status: String = OrderStatus.NEW.name,
    val items: List<OrderLineItem> = emptyList(),
    val subtotalCents: Long = 0L,
    val taxCents: Long = 0L,
    val totalCents: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: OrderStatus get() = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Reservation(
    @DocumentId val id: String = "",
    val guestName: String = "",
    val guestPhone: String = "",
    val partySize: Long = 2L,
    val slotTime: String = "",
    val tableCode: String = "",
    val status: String = ReservationStatus.UPCOMING.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: ReservationStatus get() = ReservationStatus.fromRaw(status)
}

fun formatMoney(cents: Long, currency: String = "$"): String {
    val absCents = abs(cents)
    val dollars = absCents / 100
    val rem = absCents % 100
    val sign = if (cents < 0) "-" else ""
    return String.format(Locale.US, "%s%s%d.%02d", sign, currency, dollars, rem)
}

fun elapsedMinutes(timestamp: Timestamp?): Long {
    val seconds = timestamp?.seconds ?: return 0L
    val nowSeconds = System.currentTimeMillis() / 1000L
    return ((nowSeconds - seconds) / 60L).coerceAtLeast(0L)
}

fun formatElapsedLabel(timestamp: Timestamp?): String {
    val mins = elapsedMinutes(timestamp)
    return when {
        mins < 1L -> "Just now"
        mins < 60L -> "${mins}m"
        else -> "${mins / 60}h ${mins % 60}m"
    }
}
