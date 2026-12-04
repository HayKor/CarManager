package ru.haykor.carmanager.core.data.local.entity.reminder

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.domain.CarId

@Entity(
    tableName = "reminder_snoozes",
    foreignKeys = [
        ForeignKey(
            entity = CarEntity::class,
            parentColumns = ["id"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReminderSnoozeEntity(
    @PrimaryKey val carId: CarId,
    val until: Long
)
