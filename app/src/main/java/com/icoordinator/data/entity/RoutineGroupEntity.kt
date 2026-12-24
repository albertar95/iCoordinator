package com.icoordinator.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** گروه روتین‌ها؛ sortOrder ترتیب دستی گروه‌هاست. */
@Entity(tableName = "routine_groups")
data class RoutineGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sortOrder: Int,
)
