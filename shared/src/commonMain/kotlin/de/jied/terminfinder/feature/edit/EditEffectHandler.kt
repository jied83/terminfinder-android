package de.jied.terminfinder.feature.edit

import de.jied.terminfinder.domain.BerlinTimeZone
import de.jied.terminfinder.domain.LocationCatalog
import de.jied.terminfinder.domain.MonitorScheduler
import de.jied.terminfinder.domain.TaskRepository
import de.jied.terminfinder.domain.today
import de.jied.terminfinder.logDebug
import de.jied.terminfinder.mvi.EffectHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

class EditEffectHandler(
    private val tasks: TaskRepository,
    private val scheduler: MonitorScheduler,
    private val locations: LocationCatalog,
    private val clock: Clock,
    private val timeZone: TimeZone = BerlinTimeZone,
) : EffectHandler<EditEffect, EditIntent> {

    override suspend fun handle(effect: EditEffect): EditIntent = when (effect) {
        is EditEffect.Load -> {
            val task = tasks.observeAll().first().firstOrNull { it.id == effect.taskId }
            if (task == null) EditIntent.Missing else EditIntent.Loaded(task)
        }
        is EditEffect.LoadOffices -> try {
            EditIntent.OfficesLoaded(locations.load(effect.serviceId))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            logDebug("office list for service ${effect.serviceId} failed: $failure")
            EditIntent.OfficesFailed
        }
        is EditEffect.Save -> {
            val before = tasks.observeAll().first().firstOrNull { it.id == effect.taskId }
            tasks.update(effect.taskId, effect.locations, effect.interval, effect.dates)
            val today = clock.today(timeZone)
            // Only undo the auto-pause for passed dates; a task paused by hand stays paused.
            if (before != null && before.paused && before.datesExpired(today) && effect.dates?.isExpired(today) != true) {
                logDebug("edit: task=${effect.taskId} got new dates ${effect.dates}, resuming")
                tasks.setPaused(effect.taskId, false)
            }
            scheduler.reschedule()
            EditIntent.Saved
        }
    }
}
