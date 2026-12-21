package app.uncomplace.filter

import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Sunrise and sunset for a day and a place, as minutes from local midnight.
 *
 * Null means the sun does not cross the horizon that day, which happens above the arctic circle.
 * The method is the one published in the Astronomical Almanac: good to about a minute at the
 * latitudes people live at, and it needs nothing but arithmetic, so a sun-relative schedule can
 * be worked out on the phone with no network and no library.
 */
data class SunTimes(val sunriseMinute: Int?, val sunsetMinute: Int?) {
    val hasBoth: Boolean get() = sunriseMinute != null && sunsetMinute != null
}

object SolarTimes {

    /** Official refraction and solar-disc correction, in degrees below the horizon. */
    private const val ZENITH = 90.833

    fun forDate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        utcOffsetMinutes: Int,
    ): SunTimes {
        val day = date.toEpochDay() - EPOCH_DAY_2000
        val lngHour = longitude / 15.0
        val latitudeRad = Math.toRadians(latitude)
        val offsetHours = utcOffsetMinutes / 60.0

        return SunTimes(
            sunriseMinute = event(day, lngHour, latitudeRad, offsetHours, sunrise = true),
            sunsetMinute = event(day, lngHour, latitudeRad, offsetHours, sunrise = false),
        )
    }

    private fun event(
        day: Long,
        lngHour: Double,
        latitudeRad: Double,
        offsetHours: Double,
        sunrise: Boolean,
    ): Int? {
        val transit = day + ((if (sunrise) 6.0 else 18.0) - lngHour) / 24.0
        val meanAnomaly = 0.9856 * transit - 3.289

        var trueLongitude = meanAnomaly +
            1.916 * sin(Math.toRadians(meanAnomaly)) +
            0.020 * sin(Math.toRadians(2 * meanAnomaly)) +
            282.634
        trueLongitude = normalize(trueLongitude, 360.0)

        var rightAscension = Math.toDegrees(atan(0.91764 * tan(Math.toRadians(trueLongitude))))
        rightAscension = normalize(rightAscension, 360.0)
        // Right ascension has to sit in the same quadrant as the true longitude.
        val longitudeQuadrant = (trueLongitude / 90.0).toInt() * 90.0
        val ascensionQuadrant = (rightAscension / 90.0).toInt() * 90.0
        rightAscension += longitudeQuadrant - ascensionQuadrant
        rightAscension /= 15.0

        val sinDeclination = 0.39782 * sin(Math.toRadians(trueLongitude))
        val cosDeclination = cos(asin(sinDeclination))
        val cosHourAngle = (
            cos(Math.toRadians(ZENITH)) - sinDeclination * sin(latitudeRad)
            ) / (cosDeclination * cos(latitudeRad))

        if (cosHourAngle > 1.0 || cosHourAngle < -1.0) return null

        var hourAngle = Math.toDegrees(acos(cosHourAngle))
        if (sunrise) hourAngle = 360.0 - hourAngle
        hourAngle /= 15.0

        val localMeanTime = hourAngle + rightAscension - 0.06571 * transit - 6.622
        val universalTime = normalize(localMeanTime - lngHour, 24.0)
        val localMinutes = ((universalTime + offsetHours) * 60.0).roundToInt()
        return ((localMinutes % 1440) + 1440) % 1440
    }

    private fun normalize(value: Double, period: Double): Double {
        var result = value % period
        if (result < 0) result += period
        return result
    }

    /** Days from 2000-01-01 to the Unix epoch. */
    private val EPOCH_DAY_2000 = LocalDate.of(2000, 1, 1).toEpochDay()
}
