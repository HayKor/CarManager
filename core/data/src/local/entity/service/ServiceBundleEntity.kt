package ru.haykor.carmanager.core.data.local.entity.service

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId

@Entity(
    tableName = "service_bundles",
    foreignKeys = [
        ForeignKey(
            entity = CarEntity::class,
            parentColumns = ["id"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("carId")]
)
data class ServiceBundleEntity(
    @PrimaryKey val id: ServiceBundleId,
    val carId: CarId,
    val title: String?,
    val date: Long,
    val atMileage: Long,
    val note: String?,
    val totalPriceOverride: Long?,
    val createdAt: Long,
    val updatedAt: Long
)
