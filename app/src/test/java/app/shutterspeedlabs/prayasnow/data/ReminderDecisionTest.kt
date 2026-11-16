package app.shutterspeedlabs.prayasnow.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The reminder decision rules.
 *
 * A reminder at the wrong time is worse than none: the student learns to ignore the channel,
    // and then the streak warning is ignored too. These pin the three rules and, more
 * importantly, the cases where the answer must be "nothing".
 */
class ReminderDecisionTest {

    private fun context(
        streakDays: Int = 0,
        submittedToday: Boolean = false,
        localHour: Int = 19,
        daily: Boolean = true,
        streak: Boolean = true,
        resume: Boolean = true,
        hasStaleSession: Boolean = false,
        hour: Int = 19
    ) = ReminderContext(
        streakDays = streakDays,
        submittedToday = submittedToday,
        localHour = localHour,
        dailyEnabled = daily,
        streakEnabled = streak,
        resumeEnabled = resume,
        hasStaleSession = hasStaleSession,
        reminderHour = hour
    )

    // ==================== streak ====================

    @Test
    fun `a live streak with no submission today is at risk`() {
        assertEquals(
            ReminderKind.STREAK_AT_RISK,
            chooseReminder(context(streakDays = 5))
        )
    }

    @Test
    fun `a streak already kept today is not at risk`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(
                context(streakDays = 5, submittedToday = true, daily = false, resume = false)
            )
        )
    }

    @Test
    fun `the streak reminder outranks the daily quiz`() {
        // Both are due; the permanent loss matters more than the nudge.
        assertEquals(
            ReminderKind.STREAK_AT_RISK,
            chooseReminder(context(streakDays = 3, daily = true))
        )
    }

    @Test
    fun `a disabled streak channel never fires`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(context(streakDays = 5, streak = false, daily = false, resume = false))
        )
    }

    // ==================== daily quiz ====================

    @Test
    fun `the daily quiz fires at the chosen hour`() {
        assertEquals(
            ReminderKind.DAILY_QUIZ,
            chooseReminder(context(localHour = 19, hour = 19))
        )
    }

    @Test
    fun `the daily quiz does not fire at the wrong hour`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(context(localHour = 9, hour = 19, streak = false, resume = false))
        )
    }

    @Test
    fun `the daily quiz does not fire after the student practised`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(context(submittedToday = true, streak = false, resume = false))
        )
    }

    // ==================== resume ====================

    @Test
    fun `an abandoned run is offered`() {
        assertEquals(
            ReminderKind.RESUME_TEST,
            chooseReminder(
                context(streak = false, daily = false, hasStaleSession = true)
            )
        )
    }

    @Test
    fun `a run with no stale session is not offered`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(context(streak = false, daily = false, hasStaleSession = false))
        )
    }

    // ==================== nothing ====================

    @Test
    fun `everything off produces no reminder`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(
                context(streak = false, daily = false, resume = false, hasStaleSession = true)
            )
        )
    }

    @Test
    fun `an untouched student with the daily quiz due is nudged once`() {
        // No streak, nothing submitted, hour matches: the daily quiz is the one thing to say.
        // This is the intended first-run behaviour, not an empty case.
        assertEquals(ReminderKind.DAILY_QUIZ, chooseReminder(context()))
    }

    @Test
    fun `a student who practised and has no stale run gets nothing`() {
        assertEquals(
            ReminderKind.NONE,
            chooseReminder(
                context(submittedToday = true, streak = false, daily = false, resume = false)
            )
        )
    }
}