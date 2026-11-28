package ru.haykor.carmanager.core.ui

import org.jetbrains.compose.resources.StringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.SearchError
import ru.haykor.carmanager.error_unknown
import ru.haykor.carmanager.search_error_invalid_period

fun DataError.toUiText(): StringResource = when (this) {
    DataError.Local.Unknown -> Res.string.error_unknown
}

fun SearchError.toUiText(): StringResource = when (this) {
    is SearchError.Data -> dataError.toUiText()
    SearchError.InvalidPeriod -> Res.string.search_error_invalid_period
}
