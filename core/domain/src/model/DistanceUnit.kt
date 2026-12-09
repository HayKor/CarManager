package ru.haykor.carmanager.core.domain.model

enum class DistanceUnit {
    KILOMETERS,
    MILES;

    companion object {
        val DEFAULT: DistanceUnit = KILOMETERS

        fun fromNameOrDefault(name: String?): DistanceUnit = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
