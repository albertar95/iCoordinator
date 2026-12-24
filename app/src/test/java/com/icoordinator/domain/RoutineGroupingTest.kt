package com.icoordinator.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutineGroupingTest {

    private fun section(groupId: Long?, vararg ids: Long) = RoutineSection(groupId, ids.toList())

    private val base = listOf(section(1, 10, 11), section(2), section(3, 30), section(null, 40))

    @Test
    fun sectionsKeepGroupOrderAndPutUnknownGroupsLast() {
        val result = RoutineGrouping.sections(listOf(2L, 1L), listOf(10L to 1L, 11L to null, 12L to 99L, 13L to 2L))
        assertEquals(listOf(section(2, 13), section(1, 10), section(null, 11, 12)), result)
    }

    @Test
    fun moveInsideSection() {
        val move = RoutineGrouping.moveRoutine(base, 10, down = true, collapsed = emptySet())!!
        assertEquals(section(1, 11, 10), move.sections[0])
        assertEquals(11L, move.passedRoutine)
    }

    @Test
    fun moveDownIntoNextGroup() {
        val move = RoutineGrouping.moveRoutine(base, 11, down = true, collapsed = emptySet())!!
        assertEquals(section(1, 10), move.sections[0])
        assertEquals(section(2, 11), move.sections[1])
        assertEquals(listOf<Long?>(2L), move.passedHeaders)
    }

    @Test
    fun moveUpIntoPreviousGroup() {
        val move = RoutineGrouping.moveRoutine(base, 40, down = false, collapsed = emptySet())!!
        assertEquals(section(3, 30, 40), move.sections[2])
        assertEquals(section(null), move.sections[3])
        assertEquals(listOf<Long?>(null), move.passedHeaders)
    }

    @Test
    fun collapsedGroupsAreSkipped() {
        val down = RoutineGrouping.moveRoutine(base, 11, down = true, collapsed = setOf(2L))!!
        assertEquals(section(3, 11, 30), down.sections[2])
        assertEquals(listOf<Long?>(2L, 3L), down.passedHeaders)

        val up = RoutineGrouping.moveRoutine(base, 30, down = false, collapsed = setOf(2L))!!
        assertEquals(section(1, 10, 11, 30), up.sections[0])
        assertEquals(listOf<Long?>(2L, 3L), up.passedHeaders)
    }

    @Test
    fun noMoveAtTheEnds() {
        assertNull(RoutineGrouping.moveRoutine(base, 10, down = false, collapsed = emptySet()))
        assertNull(RoutineGrouping.moveRoutine(base, 40, down = true, collapsed = emptySet()))
        assertNull(RoutineGrouping.moveRoutine(base, 30, down = true, collapsed = setOf<Long?>(null)))
    }

    @Test
    fun moveGroupKeepsUngroupedLast() {
        val move = RoutineGrouping.moveGroup(base, 1, down = true)!!
        assertEquals(listOf<Long?>(2L, 1L, 3L, null), move.sections.map { it.groupId })
        assertEquals(2L, move.passed.groupId)
        assertNull(RoutineGrouping.moveGroup(base, 1, down = false))
        assertNull(RoutineGrouping.moveGroup(base, 3, down = true))
    }
}
