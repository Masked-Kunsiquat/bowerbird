package com.lattice.features.journal.moment

import co.touchlab.kermit.Logger
import com.lattice.core.data.model.PhotoRef
import com.lattice.core.data.mood.Face
import com.lattice.core.data.reminders.LaterReminder
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.ReminderRepository
import com.lattice.core.data.settings.ReminderScheduleException
import com.lattice.core.data.settings.ReminderSettings
import com.lattice.core.data.time.AppClock
import com.lattice.core.ui.components.MomentUi
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import shared.base.result.DataResult

private val log = Logger.withTag("SaveMoment")

/** [at]'s minute of the day rounded to the nearest 5, never past 23:55. */
internal fun roundedMinute(at: LocalDateTime): Int = ((at.hour * 60 + at.minute + 2) / 5 * 5).coerceAtMost(23 * 60 + 55)

/**
 * The save moment's data (#125), shared by the entry form and the composer: the moment for a new entry,
 * and the answers to the two once-only offers: the check-in reminder, and a later time for it (#63). The answers finish even if the form
 * closes meanwhile (the moment ends as they are given).
 */
class SaveMoments(
    private val journal: JournalRepository,
    private val reminders: ReminderSettings,
    private val times: ReminderRepository,
    private val clock: AppClock,
) {
    fun today(): LocalDate = clock.today()

    /**
     * The moment for entry [entryId], at the time it was stored with ([at] if that can't be read),
     * in the phone's zone. A failed line read shows no line; unreadable reminder settings make no
     * offer. Neither blocks the close.
     */
    suspend fun build(entryId: Long, face: Face?, photo: PhotoRef?, at: Instant): MomentUi {
        val savedAt = clock.now()
        val stored = try {
            journal.item(entryId).first()?.occurredAt
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w { "stored time unreadable: the save's own time is used (${e::class.simpleName})" }
            null
        }
        val line = (journal.momentLine(entryId) as? DataResult.Success)?.data
        var later: LaterReminder? = null
        val offer = try {
            if (reminders.checkInEnabled.first()) {
                if (!reminders.laterOffered.first()) later = (times.laterCheckIn(reminders.checkInMinute.first()) as? DataResult.Success)?.data
                later != null
            } else {
                !reminders.checkInOffered.first()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w { "reminder settings unreadable: no offer (${e::class.simpleName})" }
            false
        }
        val zone = clock.timeZone()
        return MomentUi(face, photo, (stored ?: at).toLocalDateTime(zone), line, offer, savedAt = savedAt.toLocalDateTime(zone), later = later)
    }

    /**
     * "Remind me": the check-in reminder on at [moment]'s save time ([MomentUi.savedAt]: never a
     * backdated entry's time, nor when the answer came), rounded to 5 minutes, and the offer
     * answered. A [ReminderScheduleException] means the value was kept and only the reschedule
     * failed, so it carries on; a minute that was not kept leaves the reminder off and the offer
     * unanswered, so it comes back. For a [MomentUi.later] offer it is "Move it": only the time changes.
     */
    suspend fun remindMe(moment: MomentUi) = withContext(NonCancellable) {
        val minute = moment.later?.suggested ?: roundedMinute(moment.savedAt)
        if (!attempt("minute") { reminders.setCheckInMinute(minute) }) return@withContext
        if (moment.later == null) attempt("enable") { reminders.setCheckInEnabled(true) }
        answered(moment)
    }

    /** True when [block]'s value was kept (a reschedule failure after it was kept counts). */
    private suspend fun attempt(what: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: ReminderScheduleException) {
        log.e { "reminder offer: $what kept, the reschedule failed (${e::class.simpleName})" }
        true
    } catch (e: Exception) {
        log.e { "reminder offer: $what failed (${e::class.simpleName})" }
        false
    }

    /** "Not now" or "Keep 9:00 PM" (or Back): never asks that again. */
    suspend fun notNow(moment: MomentUi) = withContext(NonCancellable) { answered(moment) }

    private suspend fun answered(moment: MomentUi) {
        try {
            if (moment.later == null) reminders.markCheckInOffered() else reminders.markLaterOffered()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.e { "reminder offer: the answer could not be kept (${e::class.simpleName})" }
        }
    }
}
