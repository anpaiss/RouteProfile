package com.anpaiss.routeprofile

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/**
 * No drawing while the field is not on the page being shown; back on the page the last value goes out at once.
 * As in BigFields and BetterEta. [visibleDataTypeIds] null = page not known yet: everything draws, a wrong
 * filter would freeze the field for the whole ride.
 */
fun <T> Flow<T>.whileVisible(visibleDataTypeIds: StateFlow<Set<String>?>, dataTypeId: String): Flow<T> =
    combine(visibleDataTypeIds) { value, visible -> value to (visible == null || dataTypeId in visible) }
        .filter { it.second }.map { it.first }
