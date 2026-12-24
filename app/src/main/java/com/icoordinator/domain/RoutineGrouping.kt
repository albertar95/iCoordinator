package com.icoordinator.domain

/** یک بخش از فهرست روتین‌ها؛ groupId = null یعنی «بدون گروه» (همیشه آخرین بخش). */
data class RoutineSection(val groupId: Long?, val routineIds: List<Long>)

/**
 * نتیجه‌ی یک گام جابجایی روتین.
 * passedRoutine: روتینی که با آن جابجا شد (داخل همان بخش).
 * passedHeaders: اگر روتین به بخش دیگری رفت، سرتیترهایی که از رویشان رد شد.
 */
data class RoutineMove(
    val sections: List<RoutineSection>,
    val passedRoutine: Long? = null,
    val passedHeaders: List<Long?> = emptyList(),
)

data class GroupMove(val sections: List<RoutineSection>, val passed: RoutineSection)

/** منطق خالص گروه‌بندی و جابجایی روتین‌ها. */
object RoutineGrouping {

    /**
     * groupIds به ترتیب نمایش؛ routines جفت‌های (id, groupId) به ترتیب نمایش.
     * روتینی که گروهش وجود ندارد در «بدون گروه» می‌آید.
     */
    fun sections(groupIds: List<Long>, routines: List<Pair<Long, Long?>>): List<RoutineSection> {
        val known = groupIds.toSet()
        val byGroup = routines.groupBy({ it.second?.takeIf { id -> id in known } }, { it.first })
        return (groupIds + listOf<Long?>(null)).map { RoutineSection(it, byGroup[it].orEmpty()) }
    }

    /**
     * روتین را یک گام بالا یا پایین می‌برد. در مرز بخش به بخش بازِ بعدی/قبلی می‌رود
     * و از بخش‌های بسته رد می‌شود. اگر جایی برای رفتن نباشد null.
     */
    fun moveRoutine(
        sections: List<RoutineSection>,
        routineId: Long,
        down: Boolean,
        collapsed: Set<Long?>,
    ): RoutineMove? {
        val from = sections.indexOfFirst { routineId in it.routineIds }
        if (from < 0) return null
        val ids = sections[from].routineIds
        val index = ids.indexOf(routineId)
        val neighbour = if (down) index + 1 else index - 1
        val result = sections.toMutableList()

        if (neighbour in ids.indices) {
            val moved = ids.toMutableList()
            moved.add(neighbour, moved.removeAt(index))
            result[from] = sections[from].copy(routineIds = moved)
            return RoutineMove(result, passedRoutine = ids[neighbour])
        }

        val range = if (down) from + 1..sections.lastIndex else from - 1 downTo 0
        val to = range.firstOrNull { sections[it].groupId !in collapsed } ?: return null
        result[from] = sections[from].copy(routineIds = ids - routineId)
        val target = sections[to].routineIds
        result[to] = sections[to].copy(
            routineIds = if (down) listOf(routineId) + target else target + routineId,
        )
        val headers = if (down) from + 1..to else to + 1..from
        return RoutineMove(result, passedHeaders = headers.map { sections[it].groupId })
    }

    /** گروه را یک جایگاه بالا یا پایین می‌برد؛ «بدون گروه» جابجا نمی‌شود و آخر می‌ماند. */
    fun moveGroup(sections: List<RoutineSection>, groupId: Long, down: Boolean): GroupMove? {
        val from = sections.indexOfFirst { it.groupId == groupId }
        if (from < 0) return null
        val to = if (down) from + 1 else from - 1
        if (to !in sections.indices || sections[to].groupId == null) return null
        val result = sections.toMutableList()
        result.add(to, result.removeAt(from))
        return GroupMove(result, sections[to])
    }
}
