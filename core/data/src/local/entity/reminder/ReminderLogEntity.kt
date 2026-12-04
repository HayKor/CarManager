package ru.haykor.carmanager.core.data.local.entity.reminder

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

@Entity(
    tableName = "reminder_logs",
    primaryKeys = ["carId", "categoryId"],
    indices = [Index("categoryId"), Index("anchorRecordId")],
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
        ),

        ForeignKey(
            entity = ServiceRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["anchorRecordId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReminderLogEntity(
    val carId: CarId,
    val categoryId: ServiceCategoryId,
    val anchorRecordId: ServiceRecordId,
    val lastLevel: String
)
