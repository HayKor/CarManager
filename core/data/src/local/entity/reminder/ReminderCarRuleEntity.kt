package ru.haykor.carmanager.core.data.local.entity.reminder

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

@Entity(
    tableName = "reminder_car_rules",
    primaryKeys = ["carId", "categoryId"],
    indices = [Index("categoryId")],
    foreignKeys = [
        ForeignKey(
            entity = CarEntity::class,
            parentColumns = ["id"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        ),

        ForeignKey(
            entity = ServiceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReminderCarRuleEntity(
    val carId: CarId,
    val categoryId: ServiceCategoryId,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean
)
