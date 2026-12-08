package ru.haykor.carmanager.core.domain.model

data class FormatSettings(
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    val currency: Currency = Currency.DEFAULT
)
