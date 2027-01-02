package com.lattice.core.data.repository

import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.dao.TouchRow
import com.lattice.core.data.db.entities.SnoozeEntity
import com.lattice.core.data.db.entities.StayInTouchEntity
import com.lattice.core.data.reminders.DateInput
import com.lattice.core.data.reminders.LaterReminder
import com.lattice.core.data.reminders.TodayPlan
import com.lattice.core.data.reminders.TouchInput
import com.lattice.core.data.reminders.USUAL_DAYS
import com.lattice.core.data.reminders.dateKey
import com.lattice.core.data.reminders.laterReminder
import com.lattice.core.data.reminders.planToday
import com.lattice.core.data.reminders.touchDueOn
import com.lattice.core.data.reminders.touchKey
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.util.AppError
import com.lattice.core.data.util.InputProblem
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import shared.base.result.DataResult

data class StayInTouchView(val everyWeeks: Int, val lastWith: LocalDate?, val dueOn: LocalDate, val due: Boolean)

/** A Today plan and the day it was made for. */
data class DatedPlan(val day: LocalDate, val plan: TodayPlan)

/**
 * Today's reminders (dates and stay in touch), the stay-in-touch setting and snoozes. "Last with" is
 * the newest stored `local_date` of an entry that has the person in `entry_contacts`; a mention
 * never counts.
 */
@MustUseReturnValues
class ReminderRepository(
    private val db: LatticeDatabase,
    private val clock: AppClock,
) {
    private val dao = db.reminderDao()
    private val journalDao = db.journalDao()

    /** Re-plans whenever dates, gifts, stay-in-touch rows, contacts, details or snoozes change. */
    fun today(): Flow<TodayPlan> = datedToday().map { it.plan }

    /**
     * [today], with the day each plan was made for: a re-plan the data triggers reads the clock
     * again, so a screen formatting dates against it stays in step even past midnight.
     */
    fun datedToday(): Flow<DatedPlan> = combine(dao.dateRows(), dao.ideas(), dao.touchRows(), dao.snoozes()) { dates, ideas, touches, snoozes ->
        val ideasByPerson = ideas.groupBy({ it.personId }, { it.text })
        val day = clock.today()
        DatedPlan(
            day,
            planToday(
                today = day,
                dates = dates.map {
                    DateInput(
                        it.dateId, it.personId, it.name, it.label, it.month, it.day, it.year, it.repeatsYearly,
                        it.headsUpDays, ideasByPerson[it.personId].orEmpty(),
                    )
                },
                touches = touches.map { it.toInput(clock.timeZone()) },
                snoozes = snoozes.associate { it.itemKey to LocalDate.parse(it.until) },
            ),
        )
    }

    suspend fun planNow(): DataResult<TodayPlan> = dataCall { today().first() }

    fun stayInTouch(personId: Long): Flow<StayInTouchView?> = dao.touchRow(personId).map { row ->
        row?.let {
            val input = it.toInput(clock.timeZone())
            val dueOn = touchDueOn(input.lastWith, input.enabledOn, input.everyWeeks)
            StayInTouchView(input.everyWeeks, input.lastWith, dueOn, clock.today() >= dueOn)
        }
    }

    /** Null turns it off. 1..52 weeks turns it on, or edits it keeping `enabled_at`. */
    suspend fun setStayInTouch(personId: Long, everyWeeks: Int?): DataResult<Unit> = dataCall {
        if (everyWeeks != null && everyWeeks !in 1..52) {
            throw AppError.ValidationError.Refused(InputProblem.STAY_IN_TOUCH_RANGE)
        }
        db.writeTransaction {
            if (dao.personExists(personId) == 0) throw AppError.DatabaseError.NotFound()
            if (everyWeeks == null) {
                dao.deleteStayInTouch(personId)
                dao.deleteSnooze(touchKey(personId))
            } else {
                val existing = dao.getStayInTouch(personId)
                dao.upsertStayInTouch(
                    StayInTouchEntity(personId, everyWeeks, existing?.enabledAt ?: clock.now().toEpochMilliseconds()),
                )
            }
        }
    }

    /** Hides the item until today + [days]. A no-op when the item no longer exists. */
    suspend fun snooze(key: String, days: Int): DataResult<Unit> = dataCall {
        if (days < 1) throw AppError.ValidationError.Refused(InputProblem.SNOOZE_TOO_SHORT)
        db.writeTransaction {
            if (itemExists(key)) {
                dao.upsertSnooze(SnoozeEntity(key, clock.today().plus(days, DateTimeUnit.DAY).toString()))
            }
        }
    }

    suspend fun unsnooze(key: String): DataResult<Unit> = dataCall {
        db.writeTransaction { dao.deleteSnooze(key) }.let { }
    }

    /** Deletes snoozes that ended before today or whose item is gone. Returns how many. */
    suspend fun sweepSnoozes(): DataResult<Int> = dataCall {
        db.writeTransaction {
            val today = clock.today()
            var deleted = 0
            for (s in dao.snoozesNow()) {
                if (LocalDate.parse(s.until) < today || !itemExists(s.itemKey)) deleted += dao.deleteSnooze(s.itemKey)
            }
            deleted
        }
    }

    suspend fun entriesToday(): DataResult<Int> = dataCall { journalDao.countOnDate(clock.today().toString()) }

    /**
     * A later time for the check-in reminder at minute [reminder], if they usually write after it ([laterReminder]). Only entries
     * written on the day they are for count: a backdated or imported one doesn't say when somebody writes.
     */
    suspend fun laterCheckIn(reminder: Int): DataResult<LaterReminder?> = dataCall {
        val zone = clock.timeZone()
        val from = clock.today().minus(USUAL_DAYS - 1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val first = HashMap<String, Int>()
        for (row in journalDao.writtenSince(from.toEpochMilliseconds())) {
            val at = Instant.fromEpochMilliseconds(row.createdAt).toLocalDateTime(zone)
            if (at.date.toString() != row.localDate) continue
            val minute = at.hour * 60 + at.minute
            first[row.localDate] = minOf(first[row.localDate] ?: minute, minute)
        }
        laterReminder(first.values.toList(), reminder)
    }

    private suspend fun itemExists(key: String): Boolean {
        val id = key.substringAfter(':', "").toLongOrNull() ?: return false
        return when (key.substringBefore(':')) {
            "date" -> key == dateKey(id) && dao.dateExists(id) > 0
            "touch" -> key == touchKey(id) && dao.touchExists(id) > 0
            else -> false
        }
    }

    private fun TouchRow.toInput(zone: TimeZone) = TouchInput(
        personId = personId,
        personName = name,
        everyWeeks = everyWeeks,
        enabledOn = Instant.fromEpochMilliseconds(enabledAt).toLocalDateTime(zone).date,
        lastWith = lastWith?.let(LocalDate::parse),
        opener = opener,
    )
}
