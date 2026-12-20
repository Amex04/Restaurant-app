package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MenuCategory
import com.example.data.MenuItem
import com.example.data.formatMoney
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.LiveSyncBadge
import com.example.ui.components.StatusColors
import com.example.ui.components.StatusPill
import com.example.ui.components.menuImageDrawable
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    menuItems: List<MenuItem>,
    currency: String,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    onSaveMenuItem: (String?, String, MenuCategory, String, Long, Int, Boolean, String, List<String>) -> Unit,
    onToggleAvailability: (MenuItem, Boolean) -> Unit,
    onDeleteMenuItem: (MenuItem) -> Unit,
    onLoadStarterData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<MenuCategory?>(null) }
    var editingItem by remember { mutableStateOf<MenuItem?>(null) }

    val filtered = remember(menuItems, searchQuery, selectedCategory) {
        menuItems.filter { item ->
            val matchCat = selectedCategory == null || item.categoryEnum == selectedCategory
            val matchSearch = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true)
            matchCat && matchSearch
        }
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
                    Text(text = "Live Menu", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = "${menuItems.count { it.available }} of ${menuItems.size} items available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LiveSyncBadge(isLive = true, label = "86 SYNC")
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search dishes, ingredients...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("menu_search_input"),
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                    )
                }
                items(MenuCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyWorkspaceCard(
                    title = if (menuItems.isEmpty()) "Build your live menu" else "No matching dishes",
                    message = if (menuItems.isEmpty()) {
                        "Add dishes to sync instantly across front-of-house and kitchen, or load the sample menu."
                    } else {
                        "Try clearing your search or category filter."
                    },
                    icon = Icons.Rounded.RestaurantMenu,
                    actionLabel = if (menuItems.isEmpty()) "Load Sample Restaurant" else null,
                    onAction = if (menuItems.isEmpty()) onLoadStarterData else null,
                )
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                MenuItemCard(
                    item = item,
                    currency = currency,
                    onClick = { editingItem = item },
                    onToggleAvailable = { available -> onToggleAvailability(item, available) },
                )
            }
        }
    }

    if (showAddSheet || editingItem != null) {
        MenuEditorSheet(
            existing = editingItem,
            currency = currency,
            onDismiss = {
                editingItem = null
                onDismissAddSheet()
            },
            onSave = { id, name, cat, desc, priceCents, prep, available, imgKey, tags ->
                onSaveMenuItem(id, name, cat, desc, priceCents, prep, available, imgKey, tags)
                editingItem = null
                onDismissAddSheet()
            },
            onDelete = editingItem?.let { target ->
                {
                    onDeleteMenuItem(target)
                    editingItem = null
                }
            },
        )
    }
}

@Composable
private fun MenuItemCard(
    item: MenuItem,
    currency: String,
    onClick: () -> Unit,
    onToggleAvailable: (Boolean) -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.available) 1f else 0.72f)
            .testTag("menu_card_${item.name.lowercase().replace(" ", "_")}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                Image(
                    painter = painterResource(id = menuImageDrawable(item.imageKey)),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!item.available) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA1C1612)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "86'D",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFFFFDAD6),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.categoryEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = formatMoney(item.priceCents, currency),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Prep time",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "${item.prepMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        item.dietaryTags.firstOrNull()?.let { tag ->
                            StatusPill(
                                label = tag,
                                colors = StatusColors(
                                    bg = MaterialTheme.colorScheme.surfaceVariant,
                                    fg = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                    Switch(
                        checked = item.available,
                        onCheckedChange = onToggleAvailable,
                        modifier = Modifier.testTag("toggle_available_${item.name.lowercase().replace(" ", "_")}"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuEditorSheet(
    existing: MenuItem?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (String?, String, MenuCategory, String, Long, Int, Boolean, String, List<String>) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.categoryEnum ?: MenuCategory.MAINS) }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var priceText by remember(existing?.id) {
        mutableStateOf(if (existing != null) String.format("%.2f", existing.priceCents / 100.0) else "")
    }
    var prepText by remember(existing?.id) { mutableStateOf((existing?.prepMinutes ?: 15L).toString()) }
    var imageKey by remember(existing?.id) { mutableStateOf(existing?.imageKey ?: "mains") }
    var tagsText by remember(existing?.id) { mutableStateOf(existing?.dietaryTags?.joinToString(", ") ?: "") }
    var available by remember(existing?.id) { mutableStateOf(existing?.available ?: true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "Add Menu Dish" else "Edit Menu Dish",
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete dish", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Dish Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MenuCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) },
                    label = { Text("Price ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = prepText,
                    onValueChange = { prepText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Prep (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(300) },
                label = { Text("Description") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Tags (comma separated, e.g. GF, V)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("PHOTO STYLE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("mains" to "Grill", "pasta" to "Pasta", "dessert" to "Sweet").forEach { (key, label) ->
                    FilterChip(
                        selected = imageKey == key,
                        onClick = { imageKey = key },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Available for ordering", style = MaterialTheme.typography.titleSmall)
                Switch(checked = available, onCheckedChange = { available = it })
            }

            Button(
                onClick = {
                    val cents = ((priceText.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceAtLeast(0L)
                    val prep = prepText.toIntOrNull()?.coerceIn(0, 180) ?: 15
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(5)
                    onSave(existing?.id, name, category, description, cents, prep, available, imageKey, tags)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_menu_item_button"),
            ) {
                Text(if (existing == null) "Add to Live Menu" else "Save Changes")
            }
        }
    }
}
