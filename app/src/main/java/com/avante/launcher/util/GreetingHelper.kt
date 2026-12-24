package com.avante.launcher.util

import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.GreetingIconType
import com.avante.launcher.data.model.GreetingInfo
import java.util.Calendar

/**
 * Computes time-of-day greetings in Indonesian (`Selamat pagi/siang/sore/malam`)
 * or English (`Good morning/afternoon/evening/night`) across [GreetStyle.WARM],
 * [GreetStyle.SHORT], and [GreetStyle.FORMAL].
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
        calendar: Calendar = Calendar.getInstance(),
        language: AppLanguage = AppLanguage.INDONESIAN
    ): GreetingInfo {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 5..10 -> TimePeriod.PAGI
            in 11..14 -> TimePeriod.SIANG
            in 15..17 -> TimePeriod.SORE
            else -> TimePeriod.MALAM
        }
        val name = nickname.trim().ifEmpty { DEFAULT_NICKNAME }

        val greeting = when (language) {
            AppLanguage.INDONESIAN -> computeIndonesianGreeting(style, period, name)
            AppLanguage.ENGLISH -> computeEnglishGreeting(style, period, name)
        }

        val subtitle = when (language) {
            AppLanguage.INDONESIAN -> computeIndonesianSubtitle(style, period)
            AppLanguage.ENGLISH -> computeEnglishSubtitle(style, period)
        }

        return GreetingInfo(
            greeting = greeting,
            subtitle = subtitle,
            iconType = period.iconType
        )
    }

    private fun computeIndonesianGreeting(
        style: GreetStyle,
        period: TimePeriod,
        name: String
    ): String = when (style) {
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

    private fun computeIndonesianSubtitle(
        style: GreetStyle,
        period: TimePeriod
    ): String = when (style) {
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

    private fun computeEnglishGreeting(
        style: GreetStyle,
        period: TimePeriod,
        name: String
    ): String = when (style) {
        GreetStyle.WARM -> when (period) {
            TimePeriod.PAGI -> "Good morning, $name"
            TimePeriod.SIANG -> "Good afternoon, $name"
            TimePeriod.SORE -> "Good evening, $name"
            TimePeriod.MALAM -> "Good night, $name"
        }
        GreetStyle.SHORT -> when (period) {
            TimePeriod.PAGI -> "Morning, $name"
            TimePeriod.SIANG -> "Afternoon, $name"
            TimePeriod.SORE -> "Evening, $name"
            TimePeriod.MALAM -> "Night, $name"
        }
        GreetStyle.FORMAL -> when (period) {
            TimePeriod.PAGI -> "Good morning"
            TimePeriod.SIANG -> "Good afternoon"
            TimePeriod.SORE -> "Good evening"
            TimePeriod.MALAM -> "Good night"
        }
    }

    private fun computeEnglishSubtitle(
        style: GreetStyle,
        period: TimePeriod
    ): String = when (style) {
        GreetStyle.WARM -> when (period) {
            TimePeriod.PAGI -> "Start your morning calm with warm coffee."
            TimePeriod.SIANG -> "Time for a smooth, relaxed midday drive."
            TimePeriod.SORE -> "Accompanying a gentle drive home."
            TimePeriod.MALAM -> "Keep safe distance & drive carefully tonight."
        }
        GreetStyle.SHORT -> when (period) {
            TimePeriod.PAGI -> "Ready for a safe drive."
            TimePeriod.SIANG -> "Stay focused & relaxed."
            TimePeriod.SORE -> "Watch evening traffic."
            TimePeriod.MALAM -> "Headlights on • stay safe."
        }
        GreetStyle.FORMAL -> when (period) {
            TimePeriod.PAGI -> "Wishing you a smooth morning drive."
            TimePeriod.SIANG -> "Prioritize road safety."
            TimePeriod.SORE -> "Stay alert for evening congestion."
            TimePeriod.MALAM -> "Have a safe night drive."
        }
    }
}
