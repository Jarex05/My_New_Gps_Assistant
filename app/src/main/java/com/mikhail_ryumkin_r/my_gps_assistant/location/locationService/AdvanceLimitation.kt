package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal const val TEMPORARY_LIMITS_COMPLETION_PHRASE = "Временные ограничения скорости на маршруте закончились."

internal fun useTwoKilometerOpening(metersAhead: Float): Boolean = metersAhead > 1900f

internal data class AdvanceNotice(
    val id: Int,
    val limitation: AdvanceLimitation,
    val routeRevision: Long,
    val startsSharedPoint: Boolean = false,
)

internal fun releaseUnfinishedAdvanceAnnouncements(
    announced: MutableMap<Pair<Boolean, Int>, AdvanceLimitation>,
    queued: Iterable<AdvanceNotice>,
    interrupted: AdvanceNotice?,
) {
    for (notice in queued) announced.remove(notice.limitation.oddDirection to notice.id, notice.limitation)
    if (interrupted != null) {
        announced.remove(interrupted.limitation.oddDirection to interrupted.id, interrupted.limitation)
    }
}

// Keep one playback entry for identical ranges, preserving temporary completion.
internal fun <T, K> List<T>.mergeMatchingSpeedWarnings(
    rangeAndSpeed: (T) -> K,
    isTemporary: (T) -> Boolean,
): List<T> {
    val warnings = linkedMapOf<K, T>()
    for (item in this) {
        val key = rangeAndSpeed(item)
        val existing = warnings[key]
        if (existing == null || (!isTemporary(existing) && isTemporary(item))) {
            warnings[key] = item
        }
    }
    return warnings.values.toList()
}

internal data class AdvanceSpeechParts(
    val speed: String,
    val section: String,
    val joinLocation: Boolean = false
) {
    fun openingWithLocation(): String =
        "${speed.removeSuffix(".")} ${section.replaceFirstChar { it.lowercaseChar() }}"
}

// # Кодекс: берём границы и скорость из одной записи ограничения.
internal data class AdvanceLimitation(
    val speed: Int,
    val startKm: Int,
    val startPicket: Int,
    val endKm: Int,
    val endPicket: Int,
    val oddDirection: Boolean,
    val measuredStart: Double? = null,
    val measuredLength: Int? = null,
) {
    private val startIndex get() = (startKm - 1) * 10 + startPicket - 1
    private val endIndex get() = (endKm - 1) * 10 + endPicket - 1

    fun sameSavedWarning(other: AdvanceLimitation): Boolean =
        speed == other.speed && startKm == other.startKm && startPicket == other.startPicket &&
            endKm == other.endKm && endPicket == other.endPicket && oddDirection == other.oddDirection

    fun keepsAnnouncement(previous: AdvanceLimitation, metersAhead: Float): Boolean =
        sameSavedWarning(previous) && (this != previous || metersAhead <= 2100f)

    fun isValid(): Boolean =
        speed in 1..999 && startKm in 1..10000 && endKm in 1..10000 &&
            startPicket in 1..10 && endPicket in 1..10 &&
            (measuredStart != null || if (oddDirection) startIndex >= endIndex else startIndex <= endIndex)

    fun metersAhead(position: Float, measuredPosition: Double? = null): Float {
        measuredStart?.let { start ->
            return measuredPosition?.let { (start - it).toFloat() } ?: Float.POSITIVE_INFINITY
        }
        val start = limitationPicketEdge(startKm, startPicket, upperEdge = oddDirection)
        return if (oddDirection) position - start else start - position
    }

    // # Кодекс: отделяем скорость от места действия, чтобы сервис выдержал слышимую паузу.
    fun speechParts(
        previous: AdvanceLimitation? = null,
        startsSharedPoint: Boolean = false,
        continuationIndex: Int = 0,
        nearTwoKilometers: Boolean = true,
    ): AdvanceSpeechParts {
        // # Кодекс: считаем все пикеты участка, включая начальный и конечный, в обоих направлениях.
        val length = measuredLength ?: (kotlin.math.abs(endIndex - startIndex) + 1) * 100
        // # Кодекс: голос Богдана получает скорость целиком словами.
        val speedText = RussianLimitationWords.measure(speed, "километр", "километра", "километров") + " в час"
        val distanceText = RussianLimitationWords.distance(length)
        val duration = "Длиной $distanceText."
        val last = previous?.takeIf { it.oddDirection == oddDirection }
        val picket = RussianLimitationWords.ordinal(startPicket)
        if (last?.startKm == startKm) {
            // # Кодекс: После первой связки чередуем остальные формы без повторного «также».
            val variant = if (continuationIndex <= 0) 0 else 1 + (continuationIndex - 1) % 6
            return sameKilometerSpeech(last.startPicket == startPicket, variant, picket, speedText, distanceText)
        }
        val directionStep = if (oddDirection) -1 else 1
        val location = "${spokenKilometer(startKm)}, $picket пикете"
        // # Кодекс: при переходе на соседний километр первым делом называем его номер и пикет.
        if (last != null && startKm == last.startKm + directionStep) {
            return AdvanceSpeechParts(
                speed = "А на следующем, $location " +
                    "действует ограничение скорости $speedText.",
                section = duration
            )
        }
        val opening = if (nearTwoKilometers) {
            "Через два километра, ограничение скорости $speedText."
        } else {
            nearbyWarning()
        }
        if (startsSharedPoint) {
            return AdvanceSpeechParts(
                speed = opening,
                section = "На $location ограничение действует $distanceText.",
                joinLocation = true
            )
        }
        return AdvanceSpeechParts(
            speed = opening,
            section = "На $location. $duration",
            joinLocation = true
        )
    }

    fun nearbyWarning(): String =
        "Впереди ограничение скорости ${RussianLimitationWords.measure(speed, "километр", "километра", "километров")} в час."

    private fun sameKilometerSpeech(
        samePicket: Boolean,
        variant: Int,
        picket: String,
        speed: String,
        distance: String
    ): AdvanceSpeechParts {
        val length = "Длина участка — $distance."
        val appliesFor = "Оно действует $distance."
        val applies = "действует ограничение скорости $speed."
        val starts = "начинается ограничение скорости $speed."
        val anotherStarts = "начинается ещё одно ограничение скорости $speed."
        return if (samePicket) {
            when (variant) {
                0 -> AdvanceSpeechParts(
                    "На этом же километре и пикете также имеется ограничение скорости $speed,",
                    "Длиной $distance."
                )
                1 -> AdvanceSpeechParts("В этой же точке $applies", length)
                2 -> AdvanceSpeechParts("На том же пикете $applies", appliesFor)
                3 -> AdvanceSpeechParts("С этого же пикета $anotherStarts", length)
                4 -> AdvanceSpeechParts("На этом же пикете $starts", appliesFor)
                5 -> AdvanceSpeechParts("От этой же точки $applies", length)
                else -> AdvanceSpeechParts("И на том же пикете $applies", appliesFor)
            }
        } else {
            when (variant) {
                0 -> AdvanceSpeechParts(
                    "И также на данном километре, но только $picket пикете действует ограничение скорости $speed,",
                    "Данное ограничение имеет расстояние $distance."
                )
                1 -> AdvanceSpeechParts("На $picket пикете этого километра $applies", length)
                2 -> AdvanceSpeechParts("Далее на $picket пикете $starts", appliesFor)
                3 -> AdvanceSpeechParts("На $picket пикете $anotherStarts", length)
                4 -> AdvanceSpeechParts("На $picket пикете того же километра $applies", "Длиной $distance.")
                5 -> AdvanceSpeechParts("С ${RussianLimitationWords.picketGenitive(startPicket)} пикета $applies", length)
                else -> AdvanceSpeechParts("А на $picket пикете $applies", appliesFor)
            }
        }
    }
}

internal fun spokenKilometer(km: Int): String = "${RussianLimitationWords.kilometerOrdinal(km)} километре"

// # Кодекс: в составном порядковом числительном склоняем только последнюю часть.
private object RussianLimitationWords {
    private val units = listOf("", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять",
        "десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать",
        "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать")
    private val tens = listOf("", "", "двадцать", "тридцать", "сорок", "пятьдесят",
        "шестьдесят", "семьдесят", "восемьдесят", "девяносто")
    private val hundreds = listOf("", "сто", "двести", "триста", "четыреста",
        "пятьсот", "шестьсот", "семьсот", "восемьсот", "девятьсот")
    private val thousands = listOf("", "тысяча", "две тысячи", "три тысячи", "четыре тысячи",
        "пять тысяч", "шесть тысяч", "семь тысяч", "восемь тысяч", "девять тысяч", "десять тысяч")

    private val ordinalUnits = listOf("", "первом", "втором", "третьем", "четвёртом", "пятом", "шестом",
        "седьмом", "восьмом", "девятом", "десятом", "одиннадцатом", "двенадцатом", "тринадцатом",
        "четырнадцатом", "пятнадцатом", "шестнадцатом", "семнадцатом", "восемнадцатом", "девятнадцатом")
    private val ordinalTens = listOf("", "", "двадцатом", "тридцатом", "сороковом", "пятидесятом",
        "шестидесятом", "семидесятом", "восьмидесятом", "девяностом")
    private val ordinalHundreds = listOf("", "сотом", "двухсотом", "трёхсотом", "четырёхсотом",
        "пятисотом", "шестисотом", "семисотом", "восьмисотом", "девятисотом")
    private val ordinalThousands = listOf("", "тысячном", "двухтысячном", "трёхтысячном", "четырёхтысячном",
        "пятитысячном", "шеститысячном", "семитысячном", "восьмитысячном", "девятитысячном", "десятитысячном")

    private val picketGenitives = listOf("первого", "второго", "третьего", "четвёртого", "пятого",
        "шестого", "седьмого", "восьмого", "девятого", "десятого")

    fun picketGenitive(picket: Int): String = picketGenitives[picket - 1]

    private fun cardinal(number: Int): String {
        val tail = number % 100
        val writtenTail = if (tail < 20) units[tail] else joinWords(tens[tail / 10], units[tail % 10])
        return joinWords(thousands[number / 1000], hundreds[number / 100 % 10], writtenTail)
    }

    fun ordinal(number: Int): String {
        val tail = number % 100
        return when {
            number % 1000 == 0 -> ordinalThousands[number / 1000]
            tail == 0 -> joinWords(cardinal(number - number % 1000), ordinalHundreds[number / 100 % 10])
            tail < 20 -> joinWords(cardinal(number - tail), ordinalUnits[tail])
            tail % 10 == 0 -> joinWords(cardinal(number - tail), ordinalTens[tail / 10])
            else -> joinWords(cardinal(number - tail % 10), ordinalUnits[tail % 10])
        }
    }

    // # Кодекс: номера до тысячи произносим слитно, в более длинных сохраняем паузы между разрядами.
    fun kilometerOrdinal(number: Int): String {
        val remainder = number % 1000
        if (number < 1000 || remainder == 0) return ordinal(number)
        val tail = remainder % 100
        val hundredsPart = hundreds[remainder / 100]
        val belowThousand = when {
            tail == 0 -> ordinal(remainder)
            hundredsPart.isEmpty() -> ordinal(tail)
            tail < 20 -> "$hundredsPart ${ordinal(tail)}"
            else -> "$hundredsPart, ${ordinal(tail)}"
        }
        return "${thousands[number / 1000]}, $belowThousand"
    }

    fun measure(number: Int, one: String, few: String, many: String): String {
        val noun = when {
            number % 100 in 11..14 -> many
            number % 10 == 1 -> one
            number % 10 in 2..4 -> few
            else -> many
        }
        return "${cardinal(number)} $noun"
    }

    fun distance(meters: Int): String {
        val km = meters / 1000
        val remainder = meters % 1000
        return joinWords(
            if (km == 0) "" else measure(km, "километр", "километра", "километров"),
            if (remainder == 0) "" else measure(remainder, "метр", "метра", "метров")
        )
    }

    private fun joinWords(vararg words: String): String = words.filter(String::isNotEmpty).joinToString(" ")
}
