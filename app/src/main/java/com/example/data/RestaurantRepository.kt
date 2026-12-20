package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToLong

class RestaurantRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- Real-Time Streams ---

    fun observeSettings(userId: String): Flow<RestaurantSettings?> = flow {
        val path = "users/$userId/profile/settings"
        emitAll(
            userRoot(userId).collection("profile").document("settings")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            RestaurantSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeTables(userId: String): Flow<List<DiningTable>> = flow {
        val path = "users/$userId/tables"
        emitAll(
            userRoot(userId).collection("tables")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DiningTable::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.tableCode }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMenuItems(userId: String): Flow<List<MenuItem>> = flow {
        val path = "users/$userId/menu_items"
        emitAll(
            userRoot(userId).collection("menu_items")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MenuItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.category }, { it.name }))
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeOrders(userId: String): Flow<List<KitchenOrder>> = flow {
        val path = "users/$userId/orders"
        emitAll(
            userRoot(userId).collection("orders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        KitchenOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeReservations(userId: String): Flow<List<Reservation>> = flow {
        val path = "users/$userId/reservations"
        emitAll(
            userRoot(userId).collection("reservations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Reservation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.slotTime }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        expectedUid: String,
        error: Throwable,
        op: OperationType,
        path: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- Settings Mutations ---

    suspend fun ensureOrSaveSettings(
        restaurantName: String,
        currency: String,
        taxRatePercent: Double,
        serviceOpen: Boolean,
        isExisting: Boolean,
    ): Result<Unit> {
        var path = "users/unknown/profile/settings"
        return try {
            val uid = requireUserId()
            val cleanName = restaurantName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Restaurant name cannot be empty." }
            val cleanCurrency = currency.trim().ifEmpty { "$" }.take(6)
            val safeTax = taxRatePercent.coerceIn(0.0, 30.0)
            val ref = userRoot(uid).collection("profile").document("settings")
            path = ref.path
            if (isExisting) {
                ref.update(
                    mapOf(
                        "restaurantName" to cleanName,
                        "currency" to cleanCurrency,
                        "taxRatePercent" to safeTax,
                        "serviceOpen" to serviceOpen,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "ownerId" to uid,
                        "restaurantName" to cleanName,
                        "currency" to cleanCurrency,
                        "taxRatePercent" to safeTax,
                        "serviceOpen" to serviceOpen,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isExisting) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Dining Table Mutations ---

    suspend fun addTable(
        tableCode: String,
        zone: TableZone,
        capacity: Int,
        notes: String,
    ): Result<Unit> {
        var path = "users/unknown/tables"
        return try {
            val uid = requireUserId()
            val cleanCode = tableCode.trim().uppercase().take(16)
            require(cleanCode.isNotEmpty()) { "Table code is required." }
            val ref = userRoot(uid).collection("tables").document()
            path = ref.path
            ref.set(
                mapOf(
                    "tableCode" to cleanCode,
                    "zone" to zone.name,
                    "capacity" to capacity.coerceIn(1, 24).toLong(),
                    "status" to TableStatus.AVAILABLE.name,
                    "currentGuest" to "",
                    "activeOrderCount" to 0L,
                    "notes" to notes.trim().take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTableStatus(
        tableId: String,
        status: TableStatus,
        guestName: String,
        activeOrderCount: Long,
    ): Result<Unit> {
        var path = "users/unknown/tables/$tableId"
        return try {
            val uid = requireUserId()
            require(tableId.isNotBlank()) { "Table ID is required." }
            val ref = userRoot(uid).collection("tables").document(tableId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status.name,
                    "currentGuest" to guestName.trim().take(60),
                    "activeOrderCount" to activeOrderCount.coerceIn(0L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTable(tableId: String): Result<Unit> {
        var path = "users/unknown/tables/$tableId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("tables").document(tableId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Menu Item Mutations ---

    suspend fun saveMenuItem(
        existingId: String?,
        name: String,
        category: MenuCategory,
        description: String,
        priceCents: Long,
        prepMinutes: Int,
        available: Boolean,
        imageKey: String,
        dietaryTags: List<String>,
    ): Result<Unit> {
        var path = "users/unknown/menu_items"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Dish name is required." }
            val cleanTags = dietaryTags.map { it.trim() }.filter { it.isNotEmpty() }.take(5)
            val safePrice = priceCents.coerceIn(0L, 500_000L)
            val safePrep = prepMinutes.coerceIn(0, 180).toLong()
            val safeImage = imageKey.trim().take(40).ifEmpty { "none" }
            if (existingId.isNullOrBlank()) {
                val ref = userRoot(uid).collection("menu_items").document()
                path = ref.path
                ref.set(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.name,
                        "description" to description.trim().take(300),
                        "priceCents" to safePrice,
                        "prepMinutes" to safePrep,
                        "available" to available,
                        "imageKey" to safeImage,
                        "dietaryTags" to cleanTags,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val ref = userRoot(uid).collection("menu_items").document(existingId)
                path = ref.path
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.name,
                        "description" to description.trim().take(300),
                        "priceCents" to safePrice,
                        "prepMinutes" to safePrep,
                        "available" to available,
                        "imageKey" to safeImage,
                        "dietaryTags" to cleanTags,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun toggleMenuAvailability(itemId: String, available: Boolean): Result<Unit> {
        var path = "users/unknown/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("menu_items").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "available" to available,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItem(itemId: String): Result<Unit> {
        var path = "users/unknown/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("menu_items").document(itemId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Kitchen Order Mutations ---

    suspend fun createOrder(
        ticketNumber: String,
        table: DiningTable?,
        customTableCode: String,
        guestName: String,
        items: List<OrderLineItem>,
        taxRatePercent: Double,
        notes: String,
    ): Result<Unit> {
        var path = "users/unknown/orders"
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty() && items.size <= 30) { "Order must include 1 to 30 items." }
            val tableCode = (table?.tableCode ?: customTableCode.trim().uppercase()).ifEmpty { "TAKEOUT" }.take(20)
            val subtotal = items.sumOf { it.unitPriceCents * it.quantity }.coerceIn(0L, 10_000_000L)
            val tax = (subtotal * (taxRatePercent.coerceIn(0.0, 30.0) / 100.0)).roundToLong()
                .coerceIn(0L, 3_000_000L)
            val total = (subtotal + tax).coerceIn(0L, 13_000_000L)
            val batch = db.batch()
            val orderRef = userRoot(uid).collection("orders").document()
            path = orderRef.path
            batch.set(
                orderRef,
                mapOf(
                    "ticketNumber" to ticketNumber.trim().take(20).ifEmpty { "ORD-101" },
                    "tableId" to (table?.id ?: ""),
                    "tableCode" to tableCode,
                    "guestName" to guestName.trim().take(60),
                    "status" to OrderStatus.NEW.name,
                    "items" to items.map { it.toFirestoreMap() },
                    "subtotalCents" to subtotal,
                    "taxCents" to tax,
                    "totalCents" to total,
                    "notes" to notes.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (table != null && table.id.isNotBlank()) {
                val tblRef = userRoot(uid).collection("tables").document(table.id)
                batch.update(
                    tblRef,
                    mapOf(
                        "status" to TableStatus.OCCUPIED.name,
                        "currentGuest" to guestName.trim().ifEmpty { table.currentGuest }.take(60),
                        "activeOrderCount" to (table.activeOrderCount + 1L).coerceAtMost(50L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        order: KitchenOrder,
        nextStatus: OrderStatus,
        linkedTable: DiningTable?,
    ): Result<Unit> {
        var path = "users/unknown/orders/${order.id}"
        return try {
            val uid = requireUserId()
            require(!order.statusEnum.isTerminal) { "Completed or cancelled orders cannot be changed." }
            val batch = db.batch()
            val orderRef = userRoot(uid).collection("orders").document(order.id)
            path = orderRef.path
            batch.update(
                orderRef,
                mapOf(
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (nextStatus.isTerminal && linkedTable != null && linkedTable.id.isNotBlank()) {
                val nextCount = (linkedTable.activeOrderCount - 1L).coerceAtLeast(0L)
                val nextTableStatus = if (nextCount == 0L && nextStatus == OrderStatus.SERVED) {
                    TableStatus.CLEANING.name
                } else {
                    linkedTable.status
                }
                val tblRef = userRoot(uid).collection("tables").document(linkedTable.id)
                batch.update(
                    tblRef,
                    mapOf(
                        "status" to nextTableStatus,
                        "currentGuest" to if (nextCount == 0L) "" else linkedTable.currentGuest,
                        "activeOrderCount" to nextCount,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Reservation Mutations ---

    suspend fun addReservation(
        guestName: String,
        guestPhone: String,
        partySize: Int,
        slotTime: String,
        tableCode: String,
        notes: String,
    ): Result<Unit> {
        var path = "users/unknown/reservations"
        return try {
            val uid = requireUserId()
            val cleanGuest = guestName.trim().take(80)
            require(cleanGuest.isNotEmpty()) { "Guest name is required." }
            val ref = userRoot(uid).collection("reservations").document()
            path = ref.path
            ref.set(
                mapOf(
                    "guestName" to cleanGuest,
                    "guestPhone" to guestPhone.trim().take(30),
                    "partySize" to partySize.coerceIn(1, 30).toLong(),
                    "slotTime" to slotTime.trim().take(40).ifEmpty { "19:30" },
                    "tableCode" to tableCode.trim().uppercase().take(20),
                    "status" to ReservationStatus.UPCOMING.name,
                    "notes" to notes.trim().take(250),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReservationStatus(
        reservation: Reservation,
        nextStatus: ReservationStatus,
        matchedTable: DiningTable?,
    ): Result<Unit> {
        var path = "users/unknown/reservations/${reservation.id}"
        return try {
            val uid = requireUserId()
            require(!reservation.statusEnum.isTerminal) { "This reservation is already closed." }
            val batch = db.batch()
            val resRef = userRoot(uid).collection("reservations").document(reservation.id)
            path = resRef.path
            batch.update(
                resRef,
                mapOf(
                    "status" to nextStatus.name,
                    "tableCode" to reservation.tableCode.take(20),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (matchedTable != null && matchedTable.id.isNotBlank()) {
                val tblRef = userRoot(uid).collection("tables").document(matchedTable.id)
                when (nextStatus) {
                    ReservationStatus.SEATED -> batch.update(
                        tblRef,
                        mapOf(
                            "status" to TableStatus.OCCUPIED.name,
                            "currentGuest" to reservation.guestName.take(60),
                            "activeOrderCount" to matchedTable.activeOrderCount,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    ReservationStatus.COMPLETED -> batch.update(
                        tblRef,
                        mapOf(
                            "status" to TableStatus.CLEANING.name,
                            "currentGuest" to "",
                            "activeOrderCount" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    else -> Unit
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- One-Tap Explicit Starter Workspace Loader ---

    suspend fun loadStarterWorkspace(): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val root = userRoot(uid)
            val batch = db.batch()

            // Settings
            batch.set(
                root.collection("profile").document("settings"),
                mapOf(
                    "ownerId" to uid,
                    "restaurantName" to "Osteria Solis",
                    "currency" to "$",
                    "taxRatePercent" to 8.5,
                    "serviceOpen" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            // Tables
            val seedTables = listOf(
                Triple("tbl_t01", "T-01", listOf("MAIN_HALL", 4L, "OCCUPIED", "Elena Vance", 1L, "Window booth")),
                Triple("tbl_t02", "T-02", listOf("MAIN_HALL", 2L, "AVAILABLE", "", 0L, "Quiet corner")),
                Triple("tbl_t03", "T-03", listOf("MAIN_HALL", 6L, "RESERVED", "Marcus Thorne", 0L, "Anniversary setup")),
                Triple("tbl_t04", "T-04", listOf("PATIO", 4L, "OCCUPIED", "Nadia Patel", 1L, "Heater lamp on")),
                Triple("tbl_t05", "T-05", listOf("PATIO", 2L, "CLEANING", "", 0L, "Re-set cutlery")),
                Triple("tbl_b01", "B-01", listOf("BAR", 2L, "OCCUPIED", "Devon Brooks", 1L, "Chef tasting")),
                Triple("tbl_b02", "B-02", listOf("BAR", 2L, "AVAILABLE", "", 0L, "High top")),
                Triple("tbl_v01", "VIP-1", listOf("VIP", 8L, "RESERVED", "Sato Group", 0L, "Private wine pairing")),
            )
            seedTables.forEach { (id, code, data) ->
                batch.set(
                    root.collection("tables").document(id),
                    mapOf(
                        "tableCode" to code,
                        "zone" to data[0],
                        "capacity" to data[1],
                        "status" to data[2],
                        "currentGuest" to data[3],
                        "activeOrderCount" to data[4],
                        "notes" to data[5],
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            // Menu items
            val seedMenu = listOf(
                mapOf(
                    "id" to "menu_ribeye",
                    "name" to "Wood-Fired Prime Ribeye",
                    "category" to "MAINS",
                    "description" to "14oz dry-aged ribeye with whipped herb butter, blistered heirloom tomatoes & charred rosemary.",
                    "priceCents" to 5200L,
                    "prepMinutes" to 22L,
                    "available" to true,
                    "imageKey" to "mains",
                    "dietaryTags" to listOf("GF", "Signature"),
                ),
                mapOf(
                    "id" to "menu_tagliatelle",
                    "name" to "Saffron Scallop Tagliatelle",
                    "category" to "PASTA",
                    "description" to "House-extruded saffron ribbons tossed with seared sea scallops, crispy sage & aged pecorino.",
                    "priceCents" to 3400L,
                    "prepMinutes" to 16L,
                    "available" to true,
                    "imageKey" to "pasta",
                    "dietaryTags" to listOf("Seafood", "House-Made"),
                ),
                mapOf(
                    "id" to "menu_tart",
                    "name" to "Valrhona Espresso Tart",
                    "category" to "DESSERTS",
                    "description" to "Silky 70% dark chocolate ganache, roasted Piedmont hazelnuts & salted espresso caramel.",
                    "priceCents" to 1600L,
                    "prepMinutes" to 8L,
                    "available" to true,
                    "imageKey" to "dessert",
                    "dietaryTags" to listOf("V", "Chef Pick"),
                ),
                mapOf(
                    "id" to "menu_burrata",
                    "name" to "Charred Peach Burrata",
                    "category" to "STARTERS",
                    "description" to "Creamy Pugliese burrata, wood-grilled peaches, basil oil & sourdough crisps.",
                    "priceCents" to 1800L,
                    "prepMinutes" to 9L,
                    "available" to true,
                    "imageKey" to "pasta",
                    "dietaryTags" to listOf("V"),
                ),
                mapOf(
                    "id" to "menu_branzino",
                    "name" to "Mediterranean Branzino",
                    "category" to "MAINS",
                    "description" to "Crispy-skin fillet over fennel pollen purée with castelvetrano olive tapenade.",
                    "priceCents" to 3800L,
                    "prepMinutes" to 19L,
                    "available" to false,
                    "imageKey" to "mains",
                    "dietaryTags" to listOf("GF", "Seafood"),
                ),
                mapOf(
                    "id" to "menu_negroni",
                    "name" to "Smoked Rosemary Negroni",
                    "category" to "DRINKS",
                    "description" to "Small-batch gin, aged sweet vermouth & bitter aperitivo smoked tableside.",
                    "priceCents" to 1700L,
                    "prepMinutes" to 4L,
                    "available" to true,
                    "imageKey" to "dessert",
                    "dietaryTags" to listOf("Cocktail"),
                ),
            )
            seedMenu.forEach { raw ->
                val docId = raw["id"] as String
                val payload = raw.toMutableMap().apply {
                    remove("id")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(root.collection("menu_items").document(docId), payload)
            }

            // Orders (all start in NEW so firestore.rules create invariant passes cleanly)
            val seedOrders = listOf(
                mapOf(
                    "id" to "ord_101",
                    "ticketNumber" to "ORD-101",
                    "tableId" to "tbl_t01",
                    "tableCode" to "T-01",
                    "guestName" to "Elena Vance",
                    "status" to "NEW",
                    "items" to listOf(
                        mapOf("itemId" to "menu_ribeye", "name" to "Wood-Fired Prime Ribeye", "quantity" to 2L, "unitPriceCents" to 5200L),
                        mapOf("itemId" to "menu_negroni", "name" to "Smoked Rosemary Negroni", "quantity" to 2L, "unitPriceCents" to 1700L),
                    ),
                    "subtotalCents" to 13800L,
                    "taxCents" to 1173L,
                    "totalCents" to 14973L,
                    "notes" to "Both steaks medium rare, extra herb butter.",
                ),
                mapOf(
                    "id" to "ord_102",
                    "ticketNumber" to "ORD-102",
                    "tableId" to "tbl_t04",
                    "tableCode" to "T-04",
                    "guestName" to "Nadia Patel",
                    "status" to "NEW",
                    "items" to listOf(
                        mapOf("itemId" to "menu_tagliatelle", "name" to "Saffron Scallop Tagliatelle", "quantity" to 2L, "unitPriceCents" to 3400L),
                        mapOf("itemId" to "menu_burrata", "name" to "Charred Peach Burrata", "quantity" to 1L, "unitPriceCents" to 1800L),
                    ),
                    "subtotalCents" to 8600L,
                    "taxCents" to 731L,
                    "totalCents" to 9331L,
                    "notes" to "Allergy: no tree nuts on table.",
                ),
                mapOf(
                    "id" to "ord_103",
                    "ticketNumber" to "ORD-103",
                    "tableId" to "tbl_b01",
                    "tableCode" to "B-01",
                    "guestName" to "Devon Brooks",
                    "status" to "NEW",
                    "items" to listOf(
                        mapOf("itemId" to "menu_tart", "name" to "Valrhona Espresso Tart", "quantity" to 2L, "unitPriceCents" to 1600L),
                    ),
                    "subtotalCents" to 3200L,
                    "taxCents" to 272L,
                    "totalCents" to 3472L,
                    "notes" to "Send with two espressos.",
                ),
            )
            seedOrders.forEach { raw ->
                val docId = raw["id"] as String
                val payload = raw.toMutableMap().apply {
                    remove("id")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(root.collection("orders").document(docId), payload)
            }

            // Reservations
            val seedReservations = listOf(
                mapOf(
                    "id" to "res_1",
                    "guestName" to "Marcus Thorne",
                    "guestPhone" to "555-0148",
                    "partySize" to 6L,
                    "slotTime" to "19:30",
                    "tableCode" to "T-03",
                    "status" to "UPCOMING",
                    "notes" to "Anniversary champagne toast",
                ),
                mapOf(
                    "id" to "res_2",
                    "guestName" to "Sato Group",
                    "guestPhone" to "555-0193",
                    "partySize" to 8L,
                    "slotTime" to "20:00",
                    "tableCode" to "VIP-1",
                    "status" to "UPCOMING",
                    "notes" to "Corporate dinner, preset tasting menu",
                ),
                mapOf(
                    "id" to "res_3",
                    "guestName" to "Claire Moreau",
                    "guestPhone" to "555-0174",
                    "partySize" to 2L,
                    "slotTime" to "20:30",
                    "tableCode" to "T-02",
                    "status" to "UPCOMING",
                    "notes" to "Prefers quiet corner",
                ),
            )
            seedReservations.forEach { raw ->
                val docId = raw["id"] as String
                val payload = HashMap<String, Any>(raw).apply {
                    remove("id")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(root.collection("reservations").document(docId), payload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
