package it.bugnenno.promemoria

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class Repeat(val label: String, val shortLabel: String) {
    NONE("Mai", ""),
    DAILY("Ogni giorno", "ogni giorno"),
    WEEKDAYS("Giorni feriali", "lun–ven"),
    WEEKLY("Ogni settimana", "ogni settimana"),
    MONTHLY("Ogni mese", "ogni mese");

    /** Occorrenza successiva a [from]. */
    fun next(from: LocalDateTime): LocalDateTime = when (this) {
        NONE -> from
        DAILY -> from.plusDays(1)
        WEEKDAYS -> nextWeekday(from.plusDays(1))
        WEEKLY -> from.plusWeeks(1)
        MONTHLY -> from.plusMonths(1)
    }

    /** Prima occorrenza strettamente successiva a [nowMillis], partendo da [atMillis]. */
    fun nextAfter(atMillis: Long, nowMillis: Long): Long {
        if (this == NONE) return atMillis
        var t = toLocal(atMillis)
        val now = toLocal(nowMillis)
        do { t = next(t) } while (!t.isAfter(now))
        return t.toMillis()
    }

    companion object {
        fun parse(value: String?): Repeat = entries.firstOrNull { it.name == value } ?: NONE

        /** Se [d] cade di sabato o domenica, la sposta al lunedì. */
        fun nextWeekday(d: LocalDateTime): LocalDateTime {
            var x = d
            while (x.dayOfWeek == DayOfWeek.SATURDAY || x.dayOfWeek == DayOfWeek.SUNDAY) x = x.plusDays(1)
            return x
        }
    }
}

fun toLocal(millis: Long): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())

fun LocalDateTime.toMillis(): Long =
    atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
