package de.jied.terminfinder.feature

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import de.jied.terminfinder.FakeClock
import de.jied.terminfinder.FakeLocationCatalog
import de.jied.terminfinder.FakeScheduler
import de.jied.terminfinder.FakeTasks
import de.jied.terminfinder.domain.DateSelection
import de.jied.terminfinder.domain.MonitorTask
import de.jied.terminfinder.feature.edit.EditEffectHandler
import de.jied.terminfinder.feature.edit.EditMessage
import de.jied.terminfinder.feature.edit.EditField
import de.jied.terminfinder.feature.edit.EditIntent
import de.jied.terminfinder.feature.edit.EditViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditViewModelTest : MainDispatcherTest() {
    private val tasks = FakeTasks(MonitorTask(1, 120686, listOf(122210, 122217), 4))
    private val scheduler = FakeScheduler()
    private val offices = FakeLocationCatalog()
    private val clock = FakeClock() // 2027-01-15
    private val viewModel by lazy { EditViewModel(1, handler(), dispatcher) }

    private fun handler() = EditEffectHandler(tasks, scheduler, offices, clock, TimeZone.UTC)

    private fun pausedWith(vararg days: String) {
        tasks.tasks.value = listOf(
            MonitorTask(1, 120686, listOf(122210), 4, dates = DateSelection(days = days.toList()), paused = true),
        )
    }

    @Test
    fun savingUpcomingDatesResumesATaskPausedForPassedDates() = runTest {
        pausedWith("2027-01-10")

        viewModel.dispatch(EditIntent.DatesChanged(DateSelection(days = listOf("2027-01-20"))))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertFalse(tasks.tasks.value.single().paused)
    }

    @Test
    fun savingStillPassedDatesKeepsTheTaskPaused() = runTest {
        pausedWith("2027-01-10")

        viewModel.dispatch(EditIntent.DatesChanged(DateSelection(days = listOf("2027-01-12"))))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertTrue(tasks.tasks.value.single().paused)
    }

    @Test
    fun editingATaskPausedByHandKeepsItPaused() = runTest {
        pausedWith("2027-01-20")

        viewModel.dispatch(EditIntent.DatesChanged(DateSelection(days = listOf("2027-01-25"))))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertTrue(tasks.tasks.value.single().paused)
    }

    @Test
    fun prefillsLocationsAndInterval() {
        assertTrue(viewModel.state.value.loaded)
        assertEquals(120686, viewModel.state.value.serviceId)
        assertEquals("122210, 122217", viewModel.state.value.locations)
        assertEquals("4", viewModel.state.value.interval)
    }

    @Test
    fun savingKeepsServiceAndStoresNewValues() = runTest {
        viewModel.dispatch(EditIntent.LocationsChanged("122210"))
        viewModel.dispatch(EditIntent.IntervalChanged("6"))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertEquals(listOf(MonitorTask(1, 120686, listOf(122210), 6)), tasks.tasks.value)
        assertEquals(1, scheduler.calls)
    }

    @Test
    fun savingStoresTheDateSelectionAndClearingItMeansAnyDate() = runTest {
        val wanted = DateSelection(days = listOf("2026-10-10", "2026-10-12"))
        viewModel.dispatch(EditIntent.DatesChanged(wanted))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertEquals(wanted, tasks.tasks.value.single().dates)

        val reopened = EditViewModel(1, handler(), dispatcher)
        assertEquals(wanted, reopened.state.value.dates)
        reopened.dispatch(EditIntent.DatesChanged(null))
        reopened.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, reopened.messages.first())
        assertEquals(null, tasks.tasks.value.single().dates)
    }

    @Test
    fun anIncompleteDateSelectionBlocksSave() {
        viewModel.dispatch(EditIntent.DatesChanged(DateSelection(from = "2026-10-20", to = "2026-10-10")))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditField.DATES, viewModel.state.value.error)
        assertEquals(null, tasks.tasks.value.single().dates)
        assertEquals(0, scheduler.calls)
    }

    @Test
    fun invalidIntervalBlocksSave() {
        viewModel.dispatch(EditIntent.IntervalChanged("3"))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditField.INTERVAL, viewModel.state.value.error)
        assertEquals(listOf(MonitorTask(1, 120686, listOf(122210, 122217), 4)), tasks.tasks.value)
        assertEquals(0, scheduler.calls)
    }

    @Test
    fun invalidLocationsBlockSave() {
        viewModel.dispatch(EditIntent.LocationsChanged("122210,"))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditField.LOCATIONS, viewModel.state.value.error)
        assertEquals(listOf(MonitorTask(1, 120686, listOf(122210, 122217), 4)), tasks.tasks.value)
    }

    @Test
    fun typingANameFiltersInsteadOfOverwritingTheOffices() {
        viewModel.dispatch(EditIntent.LocationsChanged("mitte"))

        assertEquals("mitte", viewModel.state.value.locationField)
        assertEquals(listOf(122217), viewModel.state.value.visibleLocations.map { it.id })
        // the ids stay the value behind the filter, and stay checked
        assertEquals("122210, 122217", viewModel.state.value.locations)
        assertEquals(setOf(122210, 122217), viewModel.state.value.selectedLocations)
    }

    @Test
    fun filterThenToggleThenClearLeavesACleanIdList() = runTest {
        viewModel.dispatch(EditIntent.LocationsChanged("mitte"))
        val mitte = viewModel.state.value.visibleLocations.single()

        viewModel.dispatch(EditIntent.LocationToggled(mitte))
        // the filter survives the tick, so more offices can be picked from it
        assertEquals("mitte", viewModel.state.value.locationField)
        assertEquals(listOf(122217), viewModel.state.value.visibleLocations.map { it.id })

        viewModel.dispatch(EditIntent.LocationsChanged(""))

        assertEquals("122210", viewModel.state.value.locationField)
        assertEquals(listOf(122210, 122217), viewModel.state.value.visibleLocations.map { it.id })

        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertEquals(listOf(MonitorTask(1, 120686, listOf(122210), 4)), tasks.tasks.value)
    }

    @Test
    fun clearingTheIdListMeansEveryOffice() = runTest {
        viewModel.dispatch(EditIntent.LocationsChanged(""))
        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertEquals(emptyList(), tasks.tasks.value.single().locations)
    }

    @Test
    fun theOfficesOfTheEditedTaskAreOfferedAndPrefilledAsSelected() {
        assertEquals(listOf(122210, 122217), viewModel.state.value.locationOptions.map { it.id })
        assertEquals(setOf(122210, 122217), viewModel.state.value.selectedLocations)
        assertEquals(false, viewModel.state.value.locationsLoading)
    }

    @Test
    fun togglingAnOfficeOffRoundTripsThroughTheIdField() = runTest {
        val mitte = viewModel.state.value.locationOptions.single { it.id == 122217 }

        viewModel.dispatch(EditIntent.LocationToggled(mitte))
        assertEquals("122210", viewModel.state.value.locations)

        viewModel.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, viewModel.messages.first())
        assertEquals(listOf(MonitorTask(1, 120686, listOf(122210), 4)), tasks.tasks.value)
    }

    @Test
    fun anUnreachableOfficeListStillLetsTheTaskBeSaved() = runTest {
        val offline = EditViewModel(
            1,
            EditEffectHandler(
                tasks,
                scheduler,
                FakeLocationCatalog(failure = IllegalStateException("offline")),
                clock,
                TimeZone.UTC,
            ),
            dispatcher,
        )

        assertTrue(offline.state.value.locationsFailed)
        assertTrue(offline.state.value.loaded)

        offline.dispatch(EditIntent.LocationsChanged("122210"))
        offline.dispatch(EditIntent.Save)

        assertEquals(EditMessage.Done, offline.messages.first())
        assertEquals(listOf(122210), tasks.tasks.value.single().locations)
    }

    @Test
    fun missingTaskLeavesTheScreen() = runTest {
        val viewModel = EditViewModel(99, handler(), dispatcher)

        assertEquals(EditMessage.Done, viewModel.messages.first())
    }
}
