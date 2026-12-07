package ru.haykor.carmanager.core.domain.model

enum class Currency(val symbol: String) {
    RUB("₽"),
    USD("$"),
    EUR("€"),
    UAH("₴");

    companion object {
        val DEFAULT: Currency = RUB

        fun fromNameOrDefault(name: String?): Currency = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
