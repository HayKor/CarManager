package ru.haykor.carmanager.core.data.local.entity.reminder

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.ServiceCategoryId

@Entity(
    tableName = "reminder_category_rules",
    foreignKeys = [
        ForeignKey(
            entity = ServiceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReminderCategoryRuleEntity(
    @PrimaryKey val categoryId: ServiceCategoryId,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean
)
