package com.icoordinator.ui.routines

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.icoordinator.R
import com.icoordinator.data.entity.RoutineEntity
import com.icoordinator.data.entity.RoutineGroupEntity
import com.icoordinator.domain.RoutineGrouping
import com.icoordinator.domain.RoutineSection
import com.icoordinator.domain.RoutineUtils
import com.icoordinator.domain.WeekUtils
import com.icoordinator.ui.components.DeleteIconButton
import com.icoordinator.ui.components.IconCircle
import com.icoordinator.ui.components.PillButton
import com.icoordinator.ui.components.PillRow
import com.icoordinator.ui.components.TagText
import com.icoordinator.ui.components.TbIcon
import java.time.LocalDate

/** چیزی که الان کشیده می‌شود: یک روتین یا یک گروه کامل. */
private data class DragTarget(val isGroup: Boolean, val id: Long)

/** «بدون گروه» در فهرست بخش‌های بسته با این شناسه ذخیره می‌شود (شناسه‌ها از ۱ شروع می‌شوند). */
private const val UNGROUPED_KEY = 0L

/**
 * فهرست روتین‌ها به تفکیک گروه. نگه‌داشتن و کشیدن: روتین (داخل گروه یا بین گروه‌ها) و
 * سرتیتر گروه (کل گروه) را جابجا می‌کند. لمس سرتیتر، گروه را باز و بسته می‌کند.
 * Column ساده (نه LazyColumn) است تا ردیف در حال کشیدن هنگام اسکرول از بین نرود.
 */
@Composable
internal fun RoutineList(
    groups: List<RoutineGroupEntity>,
    routines: List<RoutineEntity>,
    onAddGroup: () -> Unit,
    onRenameGroup: (RoutineGroupEntity) -> Unit,
    onDeleteGroup: (RoutineGroupEntity) -> Unit,
    onEditRoutine: (RoutineEntity) -> Unit,
    onDeleteRoutine: (RoutineEntity) -> Unit,
    onArrange: (List<RoutineSection>) -> Unit,
) {
    val routineById = routines.associateBy { it.id }
    val groupById = groups.associateBy { it.id }
    val stored = remember(groups, routines) {
        RoutineGrouping.sections(groups.map { it.id }, routines.map { it.id to it.groupId })
    }

    // ترتیب محلی هنگام کشیدن؛ با تغییر داده‌ی ذخیره‌شده جایگزین می‌شود
    var order by remember { mutableStateOf(stored) }
    val latestStored by rememberUpdatedState(stored)
    var dragging by remember { mutableStateOf<DragTarget?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var travel by remember { mutableFloatStateOf(0f) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(stored) { if (dragging == null) order = stored }

    var collapsedKeys by rememberSaveable { mutableStateOf(arrayListOf<Long>()) }
    val hasGroups = groups.isNotEmpty()
    fun collapsedSet(): Set<Long?> =
        if (order.size <= 1) emptySet()
        else collapsedKeys.map { it.takeIf { key -> key != UNGROUPED_KEY } }.toSet()

    val routineHeights = remember { mutableStateMapOf<Long, Int>() }
    val headerHeights = remember { mutableStateMapOf<Long, Int>() }
    val coordinates = remember { HashMap<DragTarget, LayoutCoordinates>() }
    val viewport = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val gapPx = with(density) { 12.dp.toPx() }
    val edgePx = with(density) { 72.dp.toPx() }
    val maxScrollPx = with(density) { 10.dp.toPx() }

    fun headerStep(groupId: Long?): Float = (headerHeights[groupId ?: UNGROUPED_KEY] ?: 0) + gapPx
    fun routineStep(id: Long): Float = (routineHeights[id] ?: 0) + gapPx

    /** تا وقتی ردیف از نصف همسایه گذشته، جای آن‌ها عوض می‌شود. */
    fun settle() {
        val target = dragging ?: return
        while (dragOffset != 0f) {
            val down = dragOffset > 0f
            val sign = if (down) 1f else -1f
            val step: Float
            val next: List<RoutineSection>
            if (target.isGroup) {
                val move = RoutineGrouping.moveGroup(order, target.id, down) ?: return
                val passedId = move.passed.groupId
                val rows = if (passedId in collapsedSet()) 0f
                else move.passed.routineIds.map { routineStep(it) }.sum()
                step = headerStep(passedId) + rows
                next = move.sections
            } else {
                val move = RoutineGrouping.moveRoutine(order, target.id, down, collapsedSet()) ?: return
                val passed = move.passedRoutine
                step = if (passed != null) routineStep(passed)
                else move.passedHeaders.map { headerStep(it) }.sum()
                next = move.sections
            }
            if (step <= 0f || dragOffset * sign <= step / 2f) return
            order = next
            dragOffset -= sign * step
        }
    }

    // نزدیک لبه‌ی بالا یا پایین، فهرست خودش اسکرول می‌شود
    LaunchedEffect(dragging) {
        while (dragging != null) {
            withFrameNanos { }
            val bounds = viewport[0]?.takeIf { it.isAttached }?.boundsInRoot() ?: continue
            val top = bounds.top + edgePx
            val bottom = bounds.bottom - edgePx
            val delta = when {
                fingerY < top && travel < 0f -> -maxScrollPx * ((top - fingerY) / edgePx).coerceAtMost(1f)
                fingerY > bottom && travel > 0f -> maxScrollPx * ((fingerY - bottom) / edgePx).coerceAtMost(1f)
                else -> 0f
            }
            if (delta != 0f) {
                val used = scrollState.scrollBy(delta)
                dragOffset += used
                settle()
            }
        }
    }

    fun startDrag(target: DragTarget, at: Offset) {
        dragging = target
        dragOffset = 0f
        travel = 0f
        fingerY = coordinates[target]?.takeIf { it.isAttached }?.localToRoot(at)?.y ?: 0f
    }

    fun drag(amount: Float, position: Offset) {
        val target = dragging ?: return
        dragOffset += amount
        travel += amount
        coordinates[target]?.takeIf { it.isAttached }?.let { fingerY = it.localToRoot(position).y }
        settle()
    }

    fun endDrag(save: Boolean) {
        dragging = null
        dragOffset = 0f
        if (save) {
            if (order != latestStored) onArrange(order)
        } else {
            order = latestStored
        }
    }

    fun Modifier.draggableRow(target: DragTarget, moving: Boolean): Modifier = this
        .zIndex(if (moving) 1f else 0f)
        .graphicsLayer { translationY = if (moving) dragOffset else 0f }
        .onGloballyPositioned { coordinates[target] = it }
        .pointerInput(target) {
            detectDragGesturesAfterLongPress(
                onDragStart = { startDrag(target, it) },
                onDrag = { change, amount ->
                    change.consume()
                    drag(amount.y, change.position)
                },
                onDragEnd = { endDrag(save = true) },
                onDragCancel = { endDrag(save = false) },
            )
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewport[0] = it }
            .verticalScroll(scrollState)
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val collapsed = collapsedSet()
        order.forEach { section ->
            val group = section.groupId?.let { groupById[it] }
            // گروهی که همین الان حذف شده، تا به‌روز شدن ترتیب نشان داده نمی‌شود
            if (section.groupId != null && group == null) return@forEach
            val groupMoving = group != null && dragging == DragTarget(true, group.id)
            val isCollapsed = section.groupId in collapsed

            if (hasGroups) {
                val headerKey = section.groupId ?: UNGROUPED_KEY
                key("header", headerKey) {
                    val dragModifier = if (group != null) {
                        Modifier.draggableRow(DragTarget(true, group.id), groupMoving)
                    } else {
                        Modifier
                    }
                    GroupHeader(
                        title = group?.title ?: "بدون گروه",
                        count = section.routineIds.size,
                        collapsed = isCollapsed,
                        onToggle = {
                            collapsedKeys = ArrayList(
                                if (headerKey in collapsedKeys) collapsedKeys - headerKey
                                else collapsedKeys + headerKey,
                            )
                        },
                        onRename = group?.let { { onRenameGroup(it) } },
                        onDelete = group?.let { { onDeleteGroup(it) } },
                        modifier = dragModifier.onSizeChanged { headerHeights[headerKey] = it.height },
                    )
                }
            }

            if (!isCollapsed) {
                section.routineIds.forEach { routineId ->
                    val routine = routineById[routineId] ?: return@forEach
                    key("routine", routineId) {
                        val target = DragTarget(false, routineId)
                        // هنگام کشیدن گروه، روتین‌هایش هم همراهش حرکت می‌کنند
                        val moving = dragging == target || groupMoving
                        RoutineRow(
                            routine = routine,
                            onClick = { onEditRoutine(routine) },
                            onDelete = { onDeleteRoutine(routine) },
                            modifier = Modifier
                                .draggableRow(target, moving)
                                .onSizeChanged { routineHeights[routineId] = it.height }
                                .padding(start = if (group != null) 16.dp else 0.dp),
                        )
                    }
                }
            }
        }
        PillButton(
            text = "گروه جدید",
            onClick = onAddGroup,
            icon = R.drawable.ic_tb_folder_plus,
            outlined = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** سرتیتر گروه؛ onRename و onDelete برای «بدون گروه» null هستند. */
@Composable
private fun GroupHeader(
    title: String,
    count: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onToggle,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TbIcon(
                icon = if (collapsed) R.drawable.ic_tb_arrow_down else R.drawable.ic_tb_arrow_up,
                contentDescription = if (collapsed) "باز کردن گروه" else "بستن گروه",
                size = 20.dp,
                tint = scheme.onSurfaceVariant,
            )
            Text(
                text = "$title ($count)",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    TbIcon(R.drawable.ic_tb_pencil, "تغییر نام گروه", size = 22.dp, tint = scheme.onSurfaceVariant)
                }
            }
            if (onDelete != null) {
                DeleteIconButton(onClick = onDelete, contentDescription = "حذف گروه")
            }
        }
    }
}

@Composable
private fun RoutineRow(
    routine: RoutineEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PillRow(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        leading = { IconCircle(icon = R.drawable.ic_tb_repeat) },
        trailing = { DeleteIconButton(onClick = onDelete) },
    ) {
        Text(
            text = routine.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = "${RoutineUtils.daysLabel(routine.daysMask)} - ${routine.timeOfDay}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        TagText(
            text = "از ${WeekUtils.dateText(LocalDate.ofEpochDay(routine.startDay))}" +
                (routine.endDay?.let { " تا ${WeekUtils.dateText(LocalDate.ofEpochDay(it))}" }
                    ?: " (بدون پایان)"),
            icon = R.drawable.ic_tb_calendar_event,
        )
    }
}
