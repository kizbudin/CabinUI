package com.avante.launcher.util

import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.GanjilGenapStatus
import java.util.Calendar

/**
 * Evaluates Jakarta Ganjil/Genap (Odd-Even) compliance from the vehicle's license plate
 * and the current (or provided) calendar date, including Saturday/Sunday exemptions.
 */
object GanjilGenapHelper {

    const val DEFAULT_PLATE = "B 1235 ABC"

    private val DAYS_ID = arrayOf(
        "Minggu",
        "Senin",
        "Selasa",
        "Rabu",
        "Kamis",
        "Jumat",
        "Sabtu"
    )

    private val MONTHS_ID = arrayOf(
        "Jan",
        "Feb",
        "Mar",
        "Apr",
        "Mei",
        "Jun",
        "Jul",
        "Agu",
        "Sep",
        "Okt",
        "Nov",
        "Des"
    )

    private val DAYS_EN_SHORT = arrayOf(
        "Sun",
        "Mon",
        "Tue",
        "Wed",
        "Thu",
        "Fri",
        "Sat"
    )

    private val DAYS_EN_FULL = arrayOf(
        "Sunday",
        "Monday",
        "Tuesday",
        "Wednesday",
        "Thursday",
        "Friday",
        "Saturday"
    )

    private val MONTHS_EN = arrayOf(
        "Jan",
        "Feb",
        "Mar",
        "Apr",
        "May",
        "Jun",
        "Jul",
        "Aug",
        "Sep",
        "Oct",
        "Nov",
        "Dec"
    )

    /**
     * Evaluates Ganjil/Genap parity for [plate] at [calendar].
     *
     * When [hidePlate] is true, [GanjilGenapStatus.plate] and [GanjilGenapStatus.detailText]
     * display the masked plate while parity still uses the underlying plate digits.
     */
    fun evaluate(
        plate: String,
        calendar: Calendar = Calendar.getInstance(),
        hidePlate: Boolean = false,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): GanjilGenapStatus {
        val rawPlate = plate.trim().ifEmpty { DEFAULT_PLATE }
        val lastDigit = parseLastDigit(rawPlate) ?: 5
        val isPlateOdd = lastDigit % 2 != 0

        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val monthIndex = calendar.get(Calendar.MONTH).coerceIn(0, MONTHS_ID.lastIndex)
        val year = calendar.get(Calendar.YEAR)

        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val isDateOdd = dayOfMonth % 2 != 0
        val isAllowedToday = isWeekend || (isPlateOdd == isDateOdd)
        val visiblePlate = formatDisplayPlate(rawPlate, hidePlate)

        val dayIndex = dayOfWeek - Calendar.SUNDAY

        val formattedDate: String
        val summaryLabel: String
        val detailText: String

        if (language == AppLanguage.ENGLISH) {
            val dayShort = DAYS_EN_SHORT.getOrElse(dayIndex) { "Mon" }
            val dayFull = DAYS_EN_FULL.getOrElse(dayIndex) { "Monday" }
            formattedDate = "$dayShort, $dayOfMonth ${MONTHS_EN[monthIndex]} $year"

            val dateParity = if (isDateOdd) "Odd" else "Even"
            val plateParity = if (isPlateOdd) "Odd" else "Even"

            summaryLabel = when {
                isWeekend -> "Weekend • Odd-Even Free"
                else -> "$dateParity Date • $plateParity Plate"
            }

            detailText = when {
                isWeekend ->
                    "On $dayFull, all Jakarta Odd-Even corridors are unrestricted for plate $visiblePlate."
                isAllowedToday ->
                    "Date $dayOfMonth ($dateParity) matches last digit $lastDigit ($plateParity) on plate $visiblePlate. Free to drive."
                else ->
                    "Date $dayOfMonth is $dateParity, while plate $visiblePlate ends in $lastDigit ($plateParity). Avoid Odd-Even corridors during 06:00–10:00 & 16:00–21:00 WIB."
            }
        } else {
            val dayName = DAYS_ID.getOrElse(dayIndex) { "Senin" }
            formattedDate = "$dayName, $dayOfMonth ${MONTHS_ID[monthIndex]} $year"

            val dateParity = if (isDateOdd) "Ganjil" else "Genap"
            val plateParity = if (isPlateOdd) "Ganjil" else "Genap"

            summaryLabel = when {
                isWeekend -> "Akhir Pekan • Bebas Gage"
                isAllowedToday -> "Tgl $dateParity • Aman Gage"
                else -> "Tgl $dateParity • Plat $plateParity"
            }

            detailText = when {
                isWeekend ->
                    "Hari $dayName seluruh ruas Ganjil/Genap Jakarta bebas dilintasi kendaraan plat $visiblePlate."
                isAllowedToday ->
                    "Tanggal $dayOfMonth ($dateParity) cocok dengan digit terakhir $lastDigit ($plateParity) pada plat $visiblePlate. Bebas melintas."
                else ->
                    "Tanggal $dayOfMonth adalah $dateParity, sedangkan plat $visiblePlate berakhiran $lastDigit ($plateParity). Hindari ruas GaGe pukul 06:00–10:00 & 16:00–21:00 WIB."
            }
        }

        return GanjilGenapStatus(
            plate = visiblePlate,
            lastDigit = lastDigit,
            isPlateOdd = isPlateOdd,
            isDateOdd = isDateOdd,
            isWeekend = isWeekend,
            isAllowedToday = isAllowedToday,
            summaryLabel = summaryLabel,
            detailText = detailText,
            formattedDate = formattedDate
        )
    }

    /**
     * Parses the last numeric digit (`0..9`) from a license plate string, or `null` if none.
     */
    fun parseLastDigit(plate: String): Int? {
        val ch = plate.lastOrNull { it in '0'..'9' } ?: return null
        return ch - '0'
    }

    /**
     * Formats [plate] for display, masking digits and suffix when [hidePlate] is true.
     */
    fun formatDisplayPlate(plate: String, hidePlate: Boolean): String {
        val clean = plate.trim().ifEmpty { DEFAULT_PLATE }
        if (!hidePlate) return clean
        val prefix = clean.takeWhile { it.isLetter() }.uppercase().ifEmpty { "B" }
        return "$prefix •••• •••"
    }
}
