package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OrderStatus
import com.example.data.ReservationStatus
import com.example.data.TableStatus
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlertBg
import com.example.ui.theme.StatusAlertFg
import com.example.ui.theme.StatusAvailableBg
import com.example.ui.theme.StatusAvailableFg
import com.example.ui.theme.StatusNeutralBg
import com.example.ui.theme.StatusNeutralFg
import com.example.ui.theme.StatusOccupiedBg
import com.example.ui.theme.StatusOccupiedFg
import com.example.ui.theme.StatusPreparingBg
import com.example.ui.theme.StatusPreparingFg
import com.example.ui.theme.StatusReservedBg
import com.example.ui.theme.StatusReservedFg

data class StatusColors(val bg: Color, val fg: Color)

@Composable
fun tableStatusColors(status: TableStatus): StatusColors {
    val dark = isSystemInDarkTheme()
    return when (status) {
        TableStatus.AVAILABLE -> if (dark) StatusColors(Color(0xFF173828), Color(0xFF7CD4A6)) else StatusColors(StatusAvailableBg, StatusAvailableFg)
        TableStatus.OCCUPIED -> if (dark) StatusColors(Color(0xFF472010), Color(0xFFF69A72)) else StatusColors(StatusOccupiedBg, StatusOccupiedFg)
        TableStatus.RESERVED -> if (dark) StatusColors(Color(0xFF1A2F3D), Color(0xFF96C1DC)) else StatusColors(StatusReservedBg, StatusReservedFg)
        TableStatus.CLEANING -> if (dark) StatusColors(Color(0xFF3E2A0B), Color(0xFFF2BE6A)) else StatusColors(StatusPreparingBg, StatusPreparingFg)
    }
}

@Composable
fun orderStatusColors(status: OrderStatus): StatusColors {
    val dark = isSystemInDarkTheme()
    return when (status) {
        OrderStatus.NEW -> if (dark) StatusColors(Color(0xFF472010), Color(0xFFF69A72)) else StatusColors(StatusOccupiedBg, StatusOccupiedFg)
        OrderStatus.PREPARING -> if (dark) StatusColors(Color(0xFF3E2A0B), Color(0xFFF2BE6A)) else StatusColors(StatusPreparingBg, StatusPreparingFg)
        OrderStatus.READY -> if (dark) StatusColors(Color(0xFF173828), Color(0xFF7CD4A6)) else StatusColors(StatusAvailableBg, StatusAvailableFg)
        OrderStatus.SERVED -> if (dark) StatusColors(Color(0xFF2B231D), Color(0xFFCBBBA9)) else StatusColors(StatusNeutralBg, StatusNeutralFg)
        OrderStatus.CANCELLED -> if (dark) StatusColors(Color(0xFF421916), Color(0xFFEC847B)) else StatusColors(StatusAlertBg, StatusAlertFg)
    }
}

@Composable
fun reservationStatusColors(status: ReservationStatus): StatusColors {
    val dark = isSystemInDarkTheme()
    return when (status) {
        ReservationStatus.UPCOMING -> if (dark) StatusColors(Color(0xFF1A2F3D), Color(0xFF96C1DC)) else StatusColors(StatusReservedBg, StatusReservedFg)
        ReservationStatus.SEATED -> if (dark) StatusColors(Color(0xFF173828), Color(0xFF7CD4A6)) else StatusColors(StatusAvailableBg, StatusAvailableFg)
        ReservationStatus.COMPLETED -> if (dark) StatusColors(Color(0xFF2B231D), Color(0xFFCBBBA9)) else StatusColors(StatusNeutralBg, StatusNeutralFg)
        ReservationStatus.CANCELLED, ReservationStatus.NO_SHOW ->
            if (dark) StatusColors(Color(0xFF421916), Color(0xFFEC847B)) else StatusColors(StatusAlertBg, StatusAlertFg)
    }
}

fun menuImageDrawable(imageKey: String): Int = when (imageKey.lowercase()) {
    "mains" -> R.drawable.img_dish_mains_1797804938063
    "pasta" -> R.drawable.img_dish_pasta_1797804938860
    "dessert" -> R.drawable.img_dish_dessert_1797804938408
    else -> R.drawable.img_dish_mains_1797804938063
}

@Composable
fun StatusPill(
    label: String,
    colors: StatusColors,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = colors.bg,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = label.uppercase(),
            color = colors.fg,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun LiveSyncBadge(
    isLive: Boolean,
    label: String = if (isLive) "LIVE SYNC" else "OFFLINE",
    darkSurface: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isLive) 0.3f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )
    val bgColor = when {
        darkSurface && isLive -> Color(0xCC1B3A2B)
        darkSurface -> Color(0xCC44221F)
        isLive -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = when {
        darkSurface && isLive -> Color(0xFF9DF0C5)
        darkSurface -> Color(0xFFFFB4AB)
        isLive -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        modifier = modifier,
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.5.dp, fgColor.copy(alpha = 0.25f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(fgColor),
            )
            Icon(
                imageVector = if (isLive) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                contentDescription = if (isLive) "Cloud sync active" else "Cloud sync offline",
                tint = fgColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                color = fgColor,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun EmptyWorkspaceCard(
    title: String,
    message: String,
    icon: ImageVector = Icons.Rounded.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
