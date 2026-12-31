package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.R
import com.example.service.NotificationButtonSize
import com.example.service.NotificationItemType
import com.example.service.NotificationLayoutConfig
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import kotlin.math.roundToInt

private val NotifCardTop = Color(0xFF1A1B22)
private val NotifCardBottom = Color(0xFF121318)
private val NotifBtnFill = Color(0xFF242630)
private val NotifBtnStroke = Color(0xFF3A3D4C)
private val DangerCoral = Color(0xFFF87171)

private data class ActiveDragState(
    val item: NotificationItemType,
    val fromFrame: Boolean,
    val pointerInRoot: Offset
)

@Composable
private fun NotificationItemVisual(
    item: NotificationItemType,
    buttonSize: NotificationButtonSize,
    modifier: Modifier = Modifier,
    showPreviewText: Boolean = true
) {
    when (item) {
        NotificationItemType.TEXT -> {
            Column(
                modifier = modifier
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "อ่านนิยายเว็บ",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showPreviewText) {
                    Text(
                        text = "พร้อมอ่านเสียงภาษาไทยเบื้องหลัง",
                        color = Color(0xFFB0BEC5),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        NotificationItemType.PLAY_PAUSE -> {
            val size = buttonSize.playButtonDp.dp
            val pad = buttonSize.paddingDp.dp
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(AmberPrimary, Color(0xFFD97706))
                        )
                    )
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_notif_pause_dark),
                    contentDescription = item.label,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(size - pad * 2)
                )
            }
        }
        NotificationItemType.PREV,
        NotificationItemType.NEXT,
        NotificationItemType.STOP -> {
            val iconRes = when (item) {
                NotificationItemType.PREV -> R.drawable.ic_notif_prev
                NotificationItemType.NEXT -> R.drawable.ic_notif_next
                NotificationItemType.STOP -> R.drawable.ic_notif_stop
                else -> R.drawable.ic_notif_prev
            }
            val size = buttonSize.buttonDp.dp
            val pad = buttonSize.paddingDp.dp
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(NotifBtnFill)
                    .border(1.dp, NotifBtnStroke, CircleShape)
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = item.label,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(size - pad * 2)
                )
            }
        }
    }
}

@Composable
private fun NotificationMiniIcon(
    item: NotificationItemType,
    sizeDp: Int = 28
) {
    when (item) {
        NotificationItemType.TEXT -> {
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(NotifBtnFill)
                    .border(1.dp, NotifBtnStroke, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.TextFields,
                    contentDescription = item.label,
                    tint = AmberPrimary,
                    modifier = Modifier.size((sizeDp * 0.56f).dp)
                )
            }
        }
        NotificationItemType.PLAY_PAUSE -> {
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AmberPrimary, Color(0xFFD97706)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_notif_pause_dark),
                    contentDescription = item.label,
                    tint = Color.Unspecified,
                    modifier = Modifier.size((sizeDp * 0.54f).dp)
                )
            }
        }
        else -> {
            val iconRes = when (item) {
                NotificationItemType.PREV -> R.drawable.ic_notif_prev
                NotificationItemType.NEXT -> R.drawable.ic_notif_next
                NotificationItemType.STOP -> R.drawable.ic_notif_stop
                else -> R.drawable.ic_notif_prev
            }
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(NotifBtnFill)
                    .border(1.dp, NotifBtnStroke, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = item.label,
                    tint = Color.Unspecified,
                    modifier = Modifier.size((sizeDp * 0.52f).dp)
                )
            }
        }
    }
}

/**
 * Compact live preview card shown inside VoiceSettingsScreen.
 */
@Composable
fun NotificationLayoutPreviewCard(
    config: NotificationLayoutConfig,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("notif_layout_settings_card"),
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AmberPrimary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "รูปแบบปุ่มแจ้งเตือน",
                        tint = AmberPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "รูปแบบปุ่มแจ้งเตือน",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "แสดง ${config.items.size}/5 รายการ • ขนาด${config.buttonSize.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9CA3AF)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mini real notification frame preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.verticalGradient(listOf(NotifCardTop, NotifCardBottom)))
                    .border(1.dp, Color(0xFF2E303E), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (config.items.isEmpty()) {
                    Text(
                        text = "ยังไม่มีปุ่มหรือข้อความในกรอบแจ้งเตือน",
                        color = Color(0xFF9CA3AF),
                        fontSize = 12.sp
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (config.showText) Arrangement.Start else Arrangement.Center
                    ) {
                        config.items.forEach { item ->
                            if (item == NotificationItemType.TEXT) {
                                NotificationItemVisual(
                                    item = item,
                                    buttonSize = config.buttonSize,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                NotificationItemVisual(
                                    item = item,
                                    buttonSize = config.buttonSize,
                                    modifier = Modifier.padding(horizontal = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onEditClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_notif_layout_editor"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22232C),
                    contentColor = AmberPrimary
                ),
                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f))
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ลากจัดตำแหน่งปุ่มแจ้งเตือน",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Interactive drag-and-drop editor dialog for customizing notification buttons & text order.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationLayoutEditorDialog(
    initialConfig: NotificationLayoutConfig,
    onSave: (NotificationLayoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var items by remember { mutableStateOf(initialConfig.items) }
    var buttonSize by remember { mutableStateOf(initialConfig.buttonSize) }

    var stageOrigin by remember { mutableStateOf(Offset.Zero) }
    var frameBounds by remember { mutableStateOf<Rect?>(null) }
    var trayBounds by remember { mutableStateOf<Rect?>(null) }
    val activeItemBounds = remember { mutableStateMapOf<NotificationItemType, Rect>() }
    val trayItemBounds = remember { mutableStateMapOf<NotificationItemType, Rect>() }

    var activeDrag by remember { mutableStateOf<ActiveDragState?>(null) }

    val currentItems by rememberUpdatedState(items)
    val currentFrameBounds by rememberUpdatedState(frameBounds)
    val currentTrayBounds by rememberUpdatedState(trayBounds)

    val unusedItems = remember(items) {
        NotificationItemType.entries.filter { it !in items }
    }

    val isPointerInFrame: (Offset) -> Boolean = { pt ->
        val fb = frameBounds
        if (fb == null) false
        else {
            val padY = with(density) { 26.dp.toPx() }
            val padX = with(density) { 12.dp.toPx() }
            pt.x in (fb.left - padX)..(fb.right + padX) &&
                pt.y in (fb.top - padY)..(fb.bottom + padY)
        }
    }

    val isPointerOverFrame = activeDrag?.let { isPointerInFrame(it.pointerInRoot) } ?: false
    val isRemovingFromFrame = activeDrag?.let { it.fromFrame && !isPointerInFrame(it.pointerInRoot) } ?: false
    val isAddingFromTray = activeDrag?.let { !it.fromFrame && isPointerInFrame(it.pointerInRoot) } ?: false

    val computeInsertIndex: (NotificationItemType, Offset) -> Int = { dragged, pt ->
        val others = currentItems.filter { it != dragged }
        if (others.isEmpty()) 0
        else {
            var idx = 0
            for (other in others) {
                val b = activeItemBounds[other] ?: continue
                if (pt.x > b.center.x) {
                    idx++
                }
            }
            idx.coerceIn(0, others.size)
        }
    }

    val insertIndex = activeDrag?.let { drag ->
        if (isPointerInFrame(drag.pointerInRoot)) computeInsertIndex(drag.item, drag.pointerInRoot) else null
    }

    val handleDragEnd: () -> Unit = {
        val drag = activeDrag
        if (drag != null) {
            val fb = currentFrameBounds
            val inFrame = fb != null && run {
                val padY = with(density) { 26.dp.toPx() }
                val padX = with(density) { 12.dp.toPx() }
                drag.pointerInRoot.x in (fb.left - padX)..(fb.right + padX) &&
                    drag.pointerInRoot.y in (fb.top - padY)..(fb.bottom + padY)
            }
            val tb = currentTrayBounds
            val inTray = tb != null && drag.pointerInRoot.y >= (fb?.bottom ?: Float.MAX_VALUE)

            if (inFrame) {
                val others = currentItems.filter { it != drag.item }.toMutableList()
                val idx = computeInsertIndex(drag.item, drag.pointerInRoot).coerceIn(0, others.size)
                others.add(idx, drag.item)
                items = others
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } else if (drag.fromFrame && (inTray || !inFrame)) {
                items = currentItems.filter { it != drag.item }
                activeItemBounds.remove(drag.item)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
        activeDrag = null
    }

    val frameStrokeColor by animateColorAsState(
        targetValue = when {
            isRemovingFromFrame -> DangerCoral
            isAddingFromTray || (activeDrag?.fromFrame == true && isPointerOverFrame) -> AmberPrimary
            else -> Color(0xFF2E303E)
        },
        label = "frame_stroke_color"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .widthIn(max = 520.dp)
                .testTag("notif_editor_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF14151B),
            border = BorderStroke(1.dp, Color(0xFF2A2C38)),
            tonalElevation = 10.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        stageOrigin = coords.boundsInRoot().topLeft
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ปรับแต่งปุ่มแจ้งเตือน",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 18.sp
                            )
                            Text(
                                text = "ลากสลับตำแหน่งได้ทุกปุ่ม • ลากลงเพื่อเอาออก",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9CA3AF)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("notif_editor_close")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "ปิดหน้าต่างปรับแต่ง",
                                tint = Color(0xFFD1D5DB)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Frame label + count
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                isRemovingFromFrame -> "ปล่อยเพื่อนำออกจากแจ้งเตือน"
                                isAddingFromTray -> "ปล่อยเพื่อวางในตำแหน่งที่เลือก"
                                activeDrag?.fromFrame == true -> "เลื่อนซ้าย-ขวาเพื่อจัดตำแหน่ง"
                                else -> "กรอบแจ้งเตือนจริง"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                isRemovingFromFrame -> DangerCoral
                                activeDrag != null -> AmberPrimary
                                else -> Color(0xFFD1D5DB)
                            }
                        )
                        Text(
                            text = "${items.size}/5 รายการ",
                            fontSize = 11.sp,
                            color = AmberPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Live draggable Notification Frame
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                            .onGloballyPositioned { coords ->
                                frameBounds = coords.boundsInRoot()
                            }
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.verticalGradient(listOf(NotifCardTop, NotifCardBottom)))
                            .drawBehind {
                                val strokePx = with(density) { if (activeDrag != null) 2.dp.toPx() else 1.dp.toPx() }
                                val dash = if (activeDrag != null) {
                                    PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                } else null
                                drawRoundRect(
                                    color = frameStrokeColor,
                                    cornerRadius = CornerRadius(with(density) { 20.dp.toPx() }),
                                    style = Stroke(width = strokePx, pathEffect = dash)
                                )
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                            .testTag("notif_editor_frame"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (items.isEmpty()) {
                            Text(
                                text = if (isAddingFromTray) "ปล่อยที่นี่เพื่อเพิ่มลงในแจ้งเตือน" else "ลากปุ่มหรือข้อความมาวางในกรอบนี้",
                                color = if (isAddingFromTray) AmberPrimary else Color(0xFF9CA3AF),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (items.contains(NotificationItemType.TEXT)) {
                                    Arrangement.Start
                                } else {
                                    Arrangement.Center
                                }
                            ) {
                                val others = activeDrag?.let { d -> items.filter { it != d.item } } ?: items
                                items.forEach { item ->
                                    key(item) {
                                        val isDragged = activeDrag?.item == item
                                        val posInOthers = others.indexOf(item)
                                        val showBarBefore = activeDrag != null &&
                                            insertIndex != null &&
                                            !isDragged &&
                                            posInOthers == insertIndex

                                        if (showBarBefore) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(AmberPrimary)
                                            )
                                        }

                                        val itemAlpha by animateFloatAsState(
                                            targetValue = if (isDragged) 0.2f else 1f,
                                            animationSpec = spring(),
                                            label = "item_alpha"
                                        )

                                        Box(
                                            modifier = Modifier
                                                .then(
                                                    if (item == NotificationItemType.TEXT) {
                                                        Modifier.weight(1f)
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .alpha(itemAlpha)
                                                .onGloballyPositioned { coords ->
                                                    activeItemBounds[item] = coords.boundsInRoot()
                                                }
                                                .pointerInput(item) {
                                                    detectDragGestures(
                                                        onDragStart = { localOffset ->
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            val origin = activeItemBounds[item]?.topLeft ?: Offset.Zero
                                                            activeDrag = ActiveDragState(
                                                                item = item,
                                                                fromFrame = true,
                                                                pointerInRoot = origin + localOffset
                                                            )
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            activeDrag = activeDrag?.copy(
                                                                pointerInRoot = (activeDrag?.pointerInRoot ?: Offset.Zero) + dragAmount
                                                            )
                                                        },
                                                        onDragEnd = { handleDragEnd() },
                                                        onDragCancel = { activeDrag = null }
                                                    )
                                                }
                                                .padding(horizontal = 3.dp, vertical = 4.dp)
                                                .testTag("notif_active_item_${item.key.lowercase()}"),
                                            contentAlignment = if (item == NotificationItemType.TEXT) {
                                                Alignment.CenterStart
                                            } else {
                                                Alignment.Center
                                            }
                                        ) {
                                            NotificationItemVisual(
                                                item = item,
                                                buttonSize = buttonSize
                                            )
                                        }
                                    }
                                }

                                val showBarAtEnd = activeDrag != null &&
                                    insertIndex != null &&
                                    insertIndex == others.size
                                if (showBarAtEnd) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(AmberPrimary)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "หมายเหตุ: แถบแจ้งเตือนจริงของระบบเป็นแถวแนวนอน 1 แถว — ลากปุ่มไปซ้ายหรือขวาของข้อความได้อิสระ",
                        fontSize = 11.sp,
                        color = Color(0xFF7B8190),
                        lineHeight = 15.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Unused Items Tray
                    Text(
                        text = "ปุ่ม / รายการที่ไม่ได้ใช้",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val trayBorderColor by animateColorAsState(
                        targetValue = if (isRemovingFromFrame) DangerCoral else Color(0xFF2B2D39),
                        label = "tray_border_color"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 66.dp)
                            .onGloballyPositioned { coords ->
                                trayBounds = coords.boundsInRoot()
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isRemovingFromFrame) DangerCoral.copy(alpha = 0.08f) else Color(0xFF1A1B23)
                            )
                            .border(1.dp, trayBorderColor, RoundedCornerShape(16.dp))
                            .padding(10.dp)
                            .testTag("notif_editor_tray"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (unusedItems.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isRemovingFromFrame) {
                                        "ปล่อยที่นี่เพื่อนำออกจากกรอบแจ้งเตือน"
                                    } else {
                                        "แสดงครบทุกปุ่มแล้ว • ลากปุ่มจากกรอบลงมาที่นี่เพื่อซ่อน"
                                    },
                                    color = if (isRemovingFromFrame) DangerCoral else Color(0xFF7B8190),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                unusedItems.forEach { item ->
                                    key(item) {
                                        val isDragged = activeDrag?.item == item
                                        Row(
                                            modifier = Modifier
                                                .alpha(if (isDragged) 0.25f else 1f)
                                                .heightIn(min = 48.dp)
                                                .onGloballyPositioned { coords ->
                                                    trayItemBounds[item] = coords.boundsInRoot()
                                                }
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFF232530))
                                                .border(1.dp, Color(0xFF353848), RoundedCornerShape(14.dp))
                                                .clickable {
                                                    // Quick-add to the end of the notification frame on tap
                                                    items = items + item
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                .pointerInput(item) {
                                                    detectDragGestures(
                                                        onDragStart = { localOffset ->
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            val origin = trayItemBounds[item]?.topLeft ?: Offset.Zero
                                                            activeDrag = ActiveDragState(
                                                                item = item,
                                                                fromFrame = false,
                                                                pointerInRoot = origin + localOffset
                                                            )
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            activeDrag = activeDrag?.copy(
                                                                pointerInRoot = (activeDrag?.pointerInRoot ?: Offset.Zero) + dragAmount
                                                            )
                                                        },
                                                        onDragEnd = { handleDragEnd() },
                                                        onDragCancel = { activeDrag = null }
                                                    )
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                                .testTag("notif_tray_item_${item.key.lowercase()}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            NotificationMiniIcon(item = item, sizeDp = 28)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = item.label,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Button Size Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ขนาดปุ่ม",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD1D5DB)
                        )
                        Text(
                            text = "Android 12+ ปรับขนาดจริงทันที",
                            fontSize = 10.sp,
                            color = Color(0xFF7B8190)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NotificationButtonSize.entries.forEach { sizeOption ->
                            val selected = buttonSize == sizeOption
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        buttonSize = sizeOption
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .testTag("notif_size_${sizeOption.key}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) AmberPrimary.copy(alpha = 0.16f) else Color(0xFF1D1E27),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) AmberPrimary else Color(0xFF2F313E)
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = sizeOption.label,
                                        color = if (selected) AmberPrimary else Color(0xFFD1D5DB),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Bottom Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                items = NotificationLayoutConfig.DEFAULT_ITEMS
                                buttonSize = NotificationButtonSize.NORMAL
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("notif_editor_reset"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF3A3D4C)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE5E7EB))
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ค่าเริ่มต้น",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                onSave(NotificationLayoutConfig(items = items, buttonSize = buttonSize))
                            },
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .testTag("notif_editor_save"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberPrimary,
                                contentColor = Color(0xFF0F0F0F)
                            )
                        ) {
                            Text(
                                text = "บันทึกและใช้งาน",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Floating Drag Ghost rendered above everything in the dialog coordinate space
                val drag = activeDrag
                if (drag != null) {
                    val localX = drag.pointerInRoot.x - stageOrigin.x
                    val localY = drag.pointerInRoot.y - stageOrigin.y
                    val halfSizePx = with(density) { 26.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .zIndex(20f)
                            .offset {
                                IntOffset(
                                    x = (localX - halfSizePx).roundToInt(),
                                    y = (localY - halfSizePx).roundToInt()
                                )
                            }
                            .graphicsLayer {
                                scaleX = 1.12f
                                scaleY = 1.12f
                                shadowElevation = 18f
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (isRemovingFromFrame) DangerCoral.copy(alpha = 0.9f) else Color(0xFF262834)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (isRemovingFromFrame) Color.White else AmberPrimary,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NotificationMiniIcon(item = drag.item, sizeDp = 28)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = drag.item.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
