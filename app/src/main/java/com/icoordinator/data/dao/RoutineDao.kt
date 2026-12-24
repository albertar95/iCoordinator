package com.icoordinator.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.icoordinator.data.entity.RoutineCompletionEntity
import com.icoordinator.data.entity.RoutineEntity
import com.icoordinator.data.entity.RoutineGroupEntity
import com.icoordinator.domain.RoutineSection
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {

    @Query("SELECT * FROM routines ORDER BY sortOrder, createdAt, id")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routine_groups ORDER BY sortOrder, id")
    fun observeGroups(): Flow<List<RoutineGroupEntity>>

    @Query("SELECT MAX(sortOrder) FROM routine_groups")
    suspend fun maxGroupSortOrder(): Int?

    /** IS (و نه =) تا groupId = null هم درست مقایسه شود */
    @Query("SELECT MAX(sortOrder) FROM routines WHERE groupId IS :groupId")
    suspend fun maxRoutineSortOrder(groupId: Long?): Int?

    @Insert
    suspend fun insertGroup(group: RoutineGroupEntity): Long

    @Query("UPDATE routine_groups SET title = :title WHERE id = :id")
    suspend fun renameGroup(id: Long, title: String)

    @Query("UPDATE routine_groups SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setGroupOrder(id: Long, sortOrder: Int)

    @Query("UPDATE routines SET groupId = :groupId, sortOrder = :sortOrder WHERE id = :id")
    suspend fun setRoutinePlacement(id: Long, groupId: Long?, sortOrder: Int)

    @Query("UPDATE routines SET groupId = NULL, sortOrder = sortOrder + :offset WHERE groupId = :groupId")
    suspend fun ungroupRoutines(groupId: Long, offset: Int)

    @Query("DELETE FROM routine_groups WHERE id = :id")
    suspend fun deleteGroupRow(id: Long)

    /** حذف گروه؛ روتین‌هایش حذف نمی‌شوند و به انتهای «بدون گروه» می‌روند. */
    @Transaction
    suspend fun deleteGroup(id: Long) {
        ungroupRoutines(id, (maxRoutineSortOrder(null) ?: -1) + 1)
        deleteGroupRow(id)
    }

    /** ترتیب گروه‌ها و جای هر روتین، یک‌جا ذخیره می‌شود. */
    @Transaction
    suspend fun saveArrangement(sections: List<RoutineSection>) {
        sections.forEachIndexed { groupIndex, section ->
            section.groupId?.let { setGroupOrder(it, groupIndex) }
            section.routineIds.forEachIndexed { index, routineId ->
                setRoutinePlacement(routineId, section.groupId, index)
            }
        }
    }

    @Query("SELECT * FROM routine_completions WHERE date >= :from AND date < :to")
    fun observeCompletions(from: Long, to: Long): Flow<List<RoutineCompletionEntity>>

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Delete
    suspend fun deleteRoutine(routine: RoutineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompletion(completion: RoutineCompletionEntity)

    @Query("DELETE FROM routine_completions WHERE routineId = :routineId AND date = :date")
    suspend fun deleteCompletion(routineId: Long, date: Long)
}
