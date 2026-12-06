package de.jied.terminfinder.domain

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import terminwatcher.core.api.ServiceQuery
import terminwatcher.core.api.Status
import kotlin.time.Instant

@Serializable
data class MonitorTask(
    val id: Long,
    val serviceId: Int,
    val locations: List<Int>,
    val intervalMinutes: Int,
    val serviceName: String? = null,
    val dates: DateSelection? = null,
    val paused: Boolean = false,
) {
    val query: ServiceQuery get() = ServiceQuery(serviceId, locations, serviceName)

    fun datesExpired(today: LocalDate): Boolean = dates?.isExpired(today) ?: false
}

/** Paused tasks are neither checked nor counted when deriving the alarm period. */
fun List<MonitorTask>.active(): List<MonitorTask> = filterNot { it.paused }

@Serializable
data class CheckRecord(
    val taskId: Long,
    val at: Instant,
    val status: Status,
    val dates: List<String>,
    val newDates: List<String> = emptyList(),
    val serviceName: String? = null,
)

val Status.isParsed: Boolean get() = this == Status.AVAILABLE || this == Status.NONE

data class TaskDraft(
    val serviceId: Int,
    val locations: List<Int>,
    val intervalMinutes: Int,
    val serviceName: String? = null,
    val dates: DateSelection? = null,
)

@Serializable
data class DateSelection(
    val days: List<String> = emptyList(),
    val from: String? = null,
    val to: String? = null,
) {
    val isRange: Boolean get() = from != null || to != null

    val isValid: Boolean
        get() = if (isRange) {
            val start = from?.let(::parseDate)
            val end = to?.let(::parseDate)
            days.isEmpty() && start != null && end != null && start <= end
        } else {
            days.isNotEmpty() && days.all { parseDate(it) != null }
        }

    /** The latest wanted day, or null when the selection is invalid and therefore never expires. */
    val lastDay: LocalDate?
        get() = when {
            !isValid -> null
            isRange -> to?.let(::parseDate)
            else -> days.mapNotNull(::parseDate).maxOrNull()
        }

    // Today still counts: the portal sometimes releases same-day slots.
    fun isExpired(today: LocalDate): Boolean = lastDay?.let { it < today } ?: false

    private fun parseDate(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
}
