package de.jied.terminfinder.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Wanted dates are Bürgeramt dates, so "today" is Berlin's day whatever zone the phone is in. */
val BerlinTimeZone: TimeZone = TimeZone.of("Europe/Berlin")

fun Clock.today(timeZone: TimeZone): LocalDate = now().toLocalDateTime(timeZone).date
