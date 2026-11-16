package app.shutterspeedlabs.prayasnow.data

/**
 * Which reminder, if any, is due right now.
 *
 * Pure so the rules are unit-tested (`ReminderDecisionTest`) rather than observed over days
 * on a device — a reminder that fires at the wrong time is worse than none, because the
 * student learns to ignore the channel.
 *
 * Only one reminder is chosen per run, in priority order. Three notifications at once is a
 * notification the student turns off.
 */
enum class ReminderKind { NONE, STREAK_AT_RISK, DAILY_QUIZ, RESUME_TEST }

data class ReminderContext(
    val streakDays: Int,
    val submittedToday: Boolean,
    val localHour: Int,
    val dailyEnabled: Boolean,
    val streakEnabled: Boolean,
    val resumeEnabled: Boolean,
    val hasStaleSession: Boolean,
    val reminderHour: Int
)

fun chooseReminder(context: ReminderContext): ReminderKind = when {
    // Streak first: the loss is permanent, so it outranks a nudge.
    context.streakEnabled && context.streakDays > 0 && !context.submittedToday ->
        ReminderKind.STREAK_AT_RISK

    // The daily quiz only makes sense before the day is over and only at the hour the
    // student picked. Reminding at 9 pm about a quiz they already did is a lie.
    context.dailyEnabled && !context.submittedToday && context.localHour == context.reminderHour ->
        ReminderKind.DAILY_QUIZ

    // An abandoned run, not one the student is actively answering: the worker only counts
    // sessions untouched for an hour, and this is the last check before it says yes.
    context.resumeEnabled && context.hasStaleSession -> ReminderKind.RESUME_TEST

    else -> ReminderKind.NONE
}