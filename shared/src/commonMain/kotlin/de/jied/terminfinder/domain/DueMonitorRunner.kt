package de.jied.terminfinder.domain

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import de.jied.terminfinder.logDebug
import kotlin.time.Clock

class DueMonitorRunner(
    private val tasks: TaskRepository,
    private val log: CheckLog,
    private val checker: TerminChecker,
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val notifier: NewDatesNotifier,
    private val scheduler: MonitorScheduler,
    private val timeZone: TimeZone = BerlinTimeZone,
) : MonitorRunner {
    private val mutex = Mutex()

    override suspend fun runDue() = mutex.withLock {
        val all = tasks.observeAll().first()
        val expired = pauseExpired(all.active())
        val active = all.active().filterNot { it.id in expired }
        val period = Ticks.period(active.map { it.intervalMinutes })
        if (period == null) {
            logDebug("runDue: no active tasks (total=${all.size}), nothing to check")
            return@withLock
        }
        val latest = log.observeLatest().first()
        val now = clock.now()
        val due = active.filter { Ticks.isDue(latest[it.id]?.at, it.intervalMinutes, period, now) }
        logDebug(
            "runDue: tasks=${all.size} paused=${all.size - active.size} period=${period}m due=${due.map { it.id }}",
        )
        val known = log.knownDates()
        val notify = settings.observe().first().notifyNewDates
        due.forEach { task ->
            val record = checker.check(task, known[task.id].orEmpty())
            log.append(record)
            val name = record.serviceName?.trim()
            if (!name.isNullOrEmpty() && name != task.serviceName) {
                logDebug("runDue: task=${task.id} learned service name '$name'")
                tasks.setServiceName(task.id, name)
            }
            if (notify && record.newDates.isNotEmpty()) {
                logDebug("runDue: task=${task.id} new dates=${record.newDates}, notifying")
                notifier.notify(task, record.newDates)
            }
        }
    }

    /** Pauses tasks whose wanted dates have all passed and returns their ids. */
    private suspend fun pauseExpired(active: List<MonitorTask>): Set<Long> {
        val today = clock.today(timeZone)
        val expired = active.filter { it.datesExpired(today) }
        if (expired.isEmpty()) return emptySet()
        expired.forEach { task ->
            logDebug("runDue: task=${task.id} dates ${task.dates} passed before $today, pausing")
            tasks.setPaused(task.id, true)
        }
        // MonitorService rescheduled before this run, still counting these tasks; the alarm may now be wrong.
        scheduler.reschedule()
        return expired.mapTo(mutableSetOf()) { it.id }
    }
}
