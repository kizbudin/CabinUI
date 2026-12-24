package com.avante.launcher.util

import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.GreetingIconType
import com.avante.launcher.data.model.GreetingInfo
import java.util.Calendar

/**
 * Computes Indonesian time-of-day greetings (`Selamat pagi/siang/sore/malam`)
 * across [GreetStyle.WARM], [GreetStyle.SHORT], and [GreetStyle.FORMAL].
 */
object GreetingHelper {

    const val DEFAULT_NICKNAME = "Kizzie"

    private enum class TimePeriod(val iconType: GreetingIconType) {
        PAGI(GreetingIconType.SUN),
        SIANG(GreetingIconType.SUN),
        SORE(GreetingIconType.SUNSET),
        MALAM(GreetingIconType.MOON)
    }

    fun compute(
        nickname: String,
        style: GreetStyle,
        calendar: Calendar = Calendar.getInstance()
    ): GreetingInfo {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 5..10 -> TimePeriod.PAGI
            in 11..14 -> TimePeriod.SIANG
            in 15..17 -> TimePeriod.SORE
            else -> TimePeriod.MALAM
        }
        val name = nickname.trim().ifEmpty { DEFAULT_NICKNAME }

        val greeting = when (style) {
            GreetStyle.WARM -> when (period) {
                TimePeriod.PAGI -> "Selamat pagi, $name"
                TimePeriod.SIANG -> "Selamat siang, $name"
                TimePeriod.SORE -> "Selamat sore, $name"
                TimePeriod.MALAM -> "Selamat malam, $name"
            }
            GreetStyle.SHORT -> when (period) {
                TimePeriod.PAGI -> "Pagi, $name"
                TimePeriod.SIANG -> "Siang, $name"
                TimePeriod.SORE -> "Sore, $name"
                TimePeriod.MALAM -> "Malam, $name"
            }
            GreetStyle.FORMAL -> when (period) {
                TimePeriod.PAGI -> "Selamat pagi"
                TimePeriod.SIANG -> "Selamat siang"
                TimePeriod.SORE -> "Selamat sore"
                TimePeriod.MALAM -> "Selamat malam"
            }
        }

        val subtitle = when (style) {
            GreetStyle.WARM -> when (period) {
                TimePeriod.PAGI -> "Awali pagi dengan tenang & kopi hangat."
                TimePeriod.SIANG -> "Waktunya meluncur santai siang ini."
                TimePeriod.SORE -> "Menemani perjalanan pulang yang lembut."
                TimePeriod.MALAM -> "Jaga jarak & hati-hati di jalan malam."
            }
            GreetStyle.SHORT -> when (period) {
                TimePeriod.PAGI -> "Siap berkendara aman."
                TimePeriod.SIANG -> "Tetap fokus & santai."
                TimePeriod.SORE -> "Hati-hati arus sore."
                TimePeriod.MALAM -> "Lampu aktif • tetap aman."
            }
            GreetStyle.FORMAL -> when (period) {
                TimePeriod.PAGI -> "Semoga perjalanan pagi Anda lancar."
                TimePeriod.SIANG -> "Utamakan keselamatan berkendara."
                TimePeriod.SORE -> "Waspada kepadatan lalu lintas sore."
                TimePeriod.MALAM -> "Selamat berkendara di malam hari."
            }
        }

        return GreetingInfo(
            greeting = greeting,
            subtitle = subtitle,
            iconType = period.iconType
        )
    }
}
