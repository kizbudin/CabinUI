package com.avante.launcher.util

import com.avante.launcher.data.model.GanjilGenapStatus
import java.util.Calendar

/**
 * Evaluates Jakarta Ganjil/Genap compliance from the vehicle's license plate
 * and the current (or provided) calendar date, including Saturday/Sunday exemptions.
 */
object GanjilGenapHelper {

    const val DEFAULT_PLATE = "B 1355 UZX"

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

    /**
     * Evaluates Ganjil/Genap parity for [plate] at [calendar].
     *
     * When [hidePlate] is true, [GanjilGenapStatus.plate] and [GanjilGenapStatus.detailText]
     * display the masked plate while parity still uses the underlying plate digits.
     */
    fun evaluate(
        plate: String,
        calendar: Calendar = Calendar.getInstance(),
        hidePlate: Boolean = false
    ): GanjilGenapStatus {
        val rawPlate = plate.trim().ifEmpty { DEFAULT_PLATE }
        val lastDigit = parseLastDigit(rawPlate) ?: 5
        val isPlateOdd = lastDigit % 2 != 0

        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val monthIndex = calendar.get(Calendar.MONTH).coerceIn(0, MONTHS_ID.lastIndex)
        val year = calendar.get(Calendar.YEAR)

        val dayName = DAYS_ID.getOrElse(dayOfWeek - Calendar.SUNDAY) { "Senin" }
        val formattedDate = "$dayName, $dayOfMonth ${MONTHS_ID[monthIndex]} $year"

        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val isDateOdd = dayOfMonth % 2 != 0
        val isAllowedToday = isWeekend || (isPlateOdd == isDateOdd)

        val dateParity = if (isDateOdd) "Ganjil" else "Genap"
        val plateParity = if (isPlateOdd) "Ganjil" else "Genap"
        val visiblePlate = formatDisplayPlate(rawPlate, hidePlate)

        val summaryLabel = when {
            isWeekend -> "Akhir Pekan • Bebas Gage"
            isAllowedToday -> "Tgl $dateParity • Aman Gage"
            else -> "Tgl $dateParity • Plat $plateParity"
        }

        val detailText = when {
            isWeekend ->
                "Hari $dayName seluruh ruas Ganjil/Genap Jakarta bebas dilintasi kendaraan plat $visiblePlate."
            isAllowedToday ->
                "Tanggal $dayOfMonth ($dateParity) cocok dengan digit terakhir $lastDigit ($plateParity) pada plat $visiblePlate. Bebas melintas."
            else ->
                "Tanggal $dayOfMonth adalah $dateParity, sedangkan plat $visiblePlate berakhiran $lastDigit ($plateParity). Hindari ruas GaGe pukul 06:00–10:00 & 16:00–21:00 WIB."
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
