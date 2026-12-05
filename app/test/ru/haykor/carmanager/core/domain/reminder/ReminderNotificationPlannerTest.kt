package ru.haykor.carmanager.core.domain.reminder

import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderLog
import ru.haykor.carmanager.core.domain.model.ReminderNotification
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderSnooze
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReminderNotificationPlannerTest {

    private val now = 1_000_000L
    private val car = aCar(mileage = 100_000)
    private val category = aCategory(name = "Oil change")

    private fun status(
        category: ServiceCategory = this.category,
        level: ReminderLevel,
        anchorId: ServiceRecordId = ServiceRecordId.random(),
        remainingKm: Long? = null,
        remainingDays: Long? = null
    ): ReminderStatus {
        val anchor = ServiceRecord(
            id = anchorId,
            carId = car.id,
            atMileage = 100_000,
            price = null,
            categoryId = category.id,
            note = null,
            photoUri = null,
            date = 0,
            createdAt = 0,
            updatedAt = 0
        )
        return ReminderStatus(
            category = category,
            rule = ReminderRule(category.id, car.id, intervalKm = 10_000, intervalMonths = null, enabled = true),
            anchor = anchor,
            level = level,
            dueKm = null,
            remainingKm = remainingKm,
            dueDate = null,
            remainingDays = remainingDays,
            currentMileage = 100_000,
            isMileageEstimated = false
        )
    }

    private fun log(
        status: ReminderStatus,
        level: ReminderLevel = status.level,
        anchorId: ServiceRecordId = status.anchor.id
    ) = ReminderLog(car.id, status.category.id, anchorId, level)

    @Test
    fun `first Soon evaluation notifies and writes the log`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = emptyList(),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        val notification = plan.notifications.single()
        assertEquals(car, notification.car)
        assertEquals(listOf("Oil change"), notification.items.map { it.categoryName })
        assertEquals(listOf(ReminderLevel.SOON), notification.items.map { it.level })
        assertEquals(ReminderLog(car.id, category.id, soon.anchor.id, ReminderLevel.SOON), plan.logUpserts.single())
        assertTrue(plan.cancelCarIds.isEmpty())
    }

    @Test
    fun `same level on the next run does not notify`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = listOf(log(soon)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertTrue(plan.notifications.isEmpty())
        assertEquals(ReminderLevel.SOON, plan.logUpserts.single().lastLevel)
        assertTrue(plan.cancelCarIds.isEmpty())
    }

    @Test
    fun `OK to Soon notifies`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = listOf(log(soon, level = ReminderLevel.OK)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertEquals(1, plan.notifications.size)
        assertEquals(ReminderLevel.SOON, plan.logUpserts.single().lastLevel)
    }

    @Test
    fun `Soon to Overdue notifies`() {
        val overdue = status(level = ReminderLevel.OVERDUE, remainingKm = -1_000)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(overdue),
            logs = listOf(log(overdue, level = ReminderLevel.SOON)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertEquals(1, plan.notifications.size)
        assertEquals(listOf(ReminderLevel.OVERDUE), plan.notifications.single().items.map { it.level })
        assertEquals(ReminderLevel.OVERDUE, plan.logUpserts.single().lastLevel)
    }

    @Test
    fun `Overdue to Soon does not notify and updates the log`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = listOf(log(soon, level = ReminderLevel.OVERDUE)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertTrue(plan.notifications.isEmpty())
        assertEquals(ReminderLog(car.id, category.id, soon.anchor.id, ReminderLevel.SOON), plan.logUpserts.single())
        assertTrue(plan.cancelCarIds.isEmpty())
    }

    @Test
    fun `returning to OK cancels the car notification`() {
        val ok = status(level = ReminderLevel.OK, remainingKm = 4_000)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(ok),
            logs = listOf(log(ok, level = ReminderLevel.SOON)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertTrue(plan.notifications.isEmpty())
        assertEquals(listOf(car.id), plan.cancelCarIds)
        assertEquals(ReminderLevel.OK, plan.logUpserts.single().lastLevel)
    }

    @Test
    fun `anchor change is a first evaluation`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)
        val previousAnchor = ServiceRecordId.random()

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = listOf(ReminderLog(car.id, category.id, previousAnchor, ReminderLevel.SOON)),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertEquals(1, plan.notifications.size)
        assertEquals(ReminderLog(car.id, category.id, soon.anchor.id, ReminderLevel.SOON), plan.logUpserts.single())
    }

    @Test
    fun `snooze suppresses notifications and logs, expiry sends one summary`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val snoozed = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = emptyList(),
            snoozes = listOf(ReminderSnooze(car.id, now + 1)),
            now = now,
            notificationsEnabled = true
        )

        assertTrue(snoozed.notifications.isEmpty())
        assertTrue(snoozed.logUpserts.isEmpty())
        assertTrue(snoozed.snoozeClears.isEmpty())
        assertTrue(snoozed.cancelCarIds.isEmpty())

        val expired = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = emptyList(),
            snoozes = listOf(ReminderSnooze(car.id, now)),
            now = now,
            notificationsEnabled = true
        )

        assertEquals(1, expired.notifications.size)
        assertEquals(1, expired.notifications.single().items.size)
        assertEquals(listOf(car.id), expired.snoozeClears)
    }

    @Test
    fun `snooze expired with no active statuses cancels and updates the log`() {
        val ok = status(level = ReminderLevel.OK, remainingKm = 4_000)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(ok),
            logs = emptyList(),
            snoozes = listOf(ReminderSnooze(car.id, now - 1)),
            now = now,
            notificationsEnabled = true
        )

        assertTrue(plan.notifications.isEmpty())
        assertEquals(listOf(car.id), plan.cancelCarIds)
        assertEquals(listOf(car.id), plan.snoozeClears)
        assertEquals(ReminderLevel.OK, plan.logUpserts.single().lastLevel)
    }

    @Test
    fun `permission off returns an empty plan`() {
        val soon = status(level = ReminderLevel.SOON, remainingKm = 500)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = listOf(soon),
            logs = emptyList(),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = false
        )

        assertTrue(plan.notifications.isEmpty())
        assertTrue(plan.cancelCarIds.isEmpty())
        assertTrue(plan.logUpserts.isEmpty())
        assertTrue(plan.logDeletes.isEmpty())
        assertTrue(plan.snoozeClears.isEmpty())
    }

    @Test
    fun `car summary contains every active category`() {
        val brakes = aCategory(name = "Brakes")
        val oil = aCategory(name = "Oil change")
        val statuses = listOf(
            status(category = oil, level = ReminderLevel.SOON, remainingKm = 500),
            status(category = brakes, level = ReminderLevel.OVERDUE, remainingKm = -1_000)
        )

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = statuses,
            logs = emptyList(),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        val notification: ReminderNotification = plan.notifications.single()
        assertEquals(listOf("Brakes", "Oil change"), notification.items.map { it.categoryName })
        assertEquals(listOf(ReminderLevel.OVERDUE, ReminderLevel.SOON), notification.items.map { it.level })
        assertFalse(plan.cancelCarIds.contains(car.id))
    }

    @Test
    fun `logs for disabled rules are deleted`() {
        val disabled = aCategory(name = "Brakes")
        val stale = ReminderLog(car.id, disabled.id, ServiceRecordId.random(), ReminderLevel.SOON)

        val plan = ReminderNotificationPlanner.plan(
            cars = listOf(car),
            statuses = emptyList(),
            logs = listOf(stale),
            snoozes = emptyList(),
            now = now,
            notificationsEnabled = true
        )

        assertEquals(listOf(car.id to disabled.id), plan.logDeletes)
        assertTrue(plan.logUpserts.isEmpty())
        assertEquals(listOf(car.id), plan.cancelCarIds)
    }
}
