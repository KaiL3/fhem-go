package io.github.kail3.fhemgo.core.demo

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Made-up but plausible measurements of the demo house as functions of the
 * wall-clock time. The charts and the live readings use the same curve, so
 * the latest point of a chart matches the reading the device shows.
 *
 * The values only depend on the time, never on earlier calls: paging or
 * zooming a chart always shows the same history.
 */
internal object DemoCurves {

    /** The curve [name] at [time], or null if there is no such curve. */
    fun value(name: String, time: LocalDateTime): Double? = when (name) {
        "outdoorTemperature" -> outdoorTemperature(time)
        "outdoorHumidity" -> (78 - 15 * daily(time, peakHour = 15.0) + 6 * slowNoise(name, time) + 2 * noise(name, time))
            .coerceIn(35.0, 99.0)
        "wind" -> (2.5 + daily(time, peakHour = 14.0) + 2 * slowNoise(name, time) + 1.2 * noise(name, time)).coerceAtLeast(0.0)
        "indoorTemperature" -> 21.0 + 0.6 * daily(time, peakHour = 19.0) + 0.15 * noise(name, time)
        "indoorHumidity" -> 48 + 4 * daily(time, peakHour = 8.0) + 1.5 * noise(name, time)
        "officeCo2" -> officeCo2(time) + 25 * noise(name, time)
        "heatingDesired" -> heatingSchedule(time)
        "heatingMeasured" -> heatingMeasured(time) + 0.1 * noise(name, time)
        else -> null
    }

    /** Decimals of the readings and log lines of the curve [name]. */
    fun decimals(name: String): Int = when (name) {
        "outdoorHumidity", "indoorHumidity", "officeCo2" -> 0
        else -> 1
    }

    /** The curve [name] at [time] as FHEM would write it, e.g. `21.4`. */
    fun text(name: String, time: LocalDateTime): String? =
        value(name, time)?.let { format(it, decimals(name)) }

    fun format(value: Double, decimals: Int): String = "%.${decimals}f".format(java.util.Locale.ROOT, value)

    /**
     * Target temperature of the living room: 21 °C during the day, 18 °C at
     * night; on weekends the day starts and ends an hour later.
     */
    fun heatingSchedule(time: LocalDateTime): Double {
        val (start, end) = dayPhase(time)
        val hour = hourOf(time)
        return if (hour >= start && hour < end) DAY_TEMPERATURE else NIGHT_TEMPERATURE
    }

    private fun outdoorTemperature(time: LocalDateTime): Double {
        // Coldest in January, warmest in July.
        val season = 9.5 - 8.5 * cos(2 * PI * (time.dayOfYear - 20) / 365.25)
        return season + 3.5 * daily(time, peakHour = 15.0) + 1.2 * slowNoise("outdoorTemperature", time) +
            0.3 * noise("outdoorTemperature", time)
    }

    private fun officeCo2(time: LocalDateTime): Double {
        val hour = hourOf(time)
        val workday = time.dayOfWeek != DayOfWeek.SATURDAY && time.dayOfWeek != DayOfWeek.SUNDAY
        if (!workday || hour < 8 || hour >= 17) return OUTDOOR_CO2
        return OUTDOOR_CO2 + 550 * sin(PI * (hour - 8) / 9)
    }

    /** The room approaches the scheduled temperature after every switch, with a time constant of 40 minutes. */
    private fun heatingMeasured(time: LocalDateTime): Double {
        val switch = lastSwitch(time)
        val target = heatingSchedule(time)
        val before = heatingSchedule(switch.minusMinutes(1))
        val minutes = Duration.between(switch, time).toMinutes().toDouble()
        return before + (target - before) * (1 - exp(-minutes / HEATING_TIME_CONSTANT_MINUTES))
    }

    /** The latest switch of the heating schedule at or before [time]. */
    private fun lastSwitch(time: LocalDateTime): LocalDateTime {
        val candidates = listOf(time.toLocalDate().minusDays(1), time.toLocalDate()).flatMap { date ->
            val (start, end) = dayPhase(date.atStartOfDay())
            listOf(date.atTime(start.toInt(), 0), date.atTime(end.toInt(), 0))
        }
        // Yesterday's switches always qualify, so there is a result.
        return candidates.filter { !it.isAfter(time) }.maxBy { it.toEpochSecond(ZoneOffset.UTC) }
    }

    private fun dayPhase(time: LocalDateTime): Pair<Double, Double> =
        if (time.dayOfWeek == DayOfWeek.SATURDAY || time.dayOfWeek == DayOfWeek.SUNDAY) 7.0 to 23.0 else 6.0 to 22.0

    /** 1 at [peakHour], -1 twelve hours later. */
    private fun daily(time: LocalDateTime, peakHour: Double): Double = cos(2 * PI * (hourOf(time) - peakHour) / 24)

    private fun hourOf(time: LocalDateTime): Double = time.hour + time.minute / 60.0 + time.second / 3600.0

    /** Small changes from one ten-minute slot to the next. */
    private fun noise(name: String, time: LocalDateTime): Double = smoothNoise(name, time, NOISE_SLOT_SECONDS)

    /** Changes of the weather over hours. */
    private fun slowNoise(name: String, time: LocalDateTime): Double = smoothNoise("$name/slow", time, SLOW_NOISE_SLOT_SECONDS)

    /** A random value in -1..1 per slot, interpolated linearly in between, the same on every call. */
    private fun smoothNoise(name: String, time: LocalDateTime, slotSeconds: Long): Double {
        val position = time.toEpochSecond(ZoneOffset.UTC).toDouble() / slotSeconds
        val slot = floor(position).toLong()
        val fraction = position - slot
        val first = slotValue(name, slot)
        return first + (slotValue(name, slot + 1) - first) * fraction
    }

    private fun slotValue(name: String, slot: Long): Double =
        Random(name.hashCode().toLong() * SEED_FACTOR + slot).nextDouble(-1.0, 1.0)

    private const val DAY_TEMPERATURE = 21.0
    private const val NIGHT_TEMPERATURE = 18.0
    private const val HEATING_TIME_CONSTANT_MINUTES = 40.0
    private const val OUTDOOR_CO2 = 420.0
    private const val NOISE_SLOT_SECONDS = 10 * 60L
    private const val SLOW_NOISE_SLOT_SECONDS = 6 * 60 * 60L
    private const val SEED_FACTOR = 1_000_003L
}
