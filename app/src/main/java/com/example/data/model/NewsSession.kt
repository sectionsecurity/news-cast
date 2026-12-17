package com.example.data.model

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class NewsSession(
    val displayName: String,
    val defaultHour: Int,
    val defaultMinute: Int,
    val targetFileName: String,
    val defaultMessage: String
) {
    MORNING(
        displayName = "Morning",
        defaultHour = 7,
        defaultMinute = 30,
        targetFileName = "NEWS_MORNING.mp3",
        defaultMessage = "🙏 *നമസ്കാരം* 🙏\n\n📡 ആകാശവാണി തിരുവനന്തപുരം\n\nപ്രഭാത വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"
    ),
    NOON(
        displayName = "Noon",
        defaultHour = 12,
        defaultMinute = 50,
        targetFileName = "NEWS_NOON.mp3",
        defaultMessage = "🙏 *നമസ്കാരം* 🙏\n\n📡 ആകാശവാണി തിരുവനന്തപുരം\n\nഉച്ച വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"
    ),
    EVENING(
        displayName = "Evening",
        defaultHour = 18,
        defaultMinute = 30,
        targetFileName = "NEWS_EVENING.mp3",
        defaultMessage = "🙏 *നമസ്കാരം* 🙏\n\n📡 ആകാശവാണി തിരുവനന്തപുരം\n\nസായാഹ്ന വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"
    );

    fun defaultTimeFormatted(): String =
        LocalTime.of(defaultHour, defaultMinute)
            .format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))
}
