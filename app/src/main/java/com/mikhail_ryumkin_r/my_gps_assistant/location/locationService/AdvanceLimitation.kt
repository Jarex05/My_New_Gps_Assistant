package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal data class AdvanceSpeechParts(val speed: String, val section: String)

// Codex: берём границы и скорость из одной записи ограничения.
internal data class AdvanceLimitation(
    val speed: Int,
    val startKm: Int,
    val startPicket: Int,
    val endKm: Int,
    val endPicket: Int,
    val oddDirection: Boolean
) {
    private val startIndex get() = (startKm - 1) * 10 + startPicket - 1
    private val endIndex get() = (endKm - 1) * 10 + endPicket - 1

    fun isValid(): Boolean =
        speed in 1..999 && startKm in 1..10000 && endKm in 1..10000 &&
            startPicket in 1..10 && endPicket in 1..10 &&
            (if (oddDirection) startIndex >= endIndex else startIndex <= endIndex)

    fun metersAhead(position: Float): Float {
        val start = limitationPicketEdge(startKm, startPicket, upperEdge = oddDirection)
        return if (oddDirection) position - start else start - position
    }

    // Codex: отделяем скорость от места действия, чтобы сервис выдержал слышимую паузу.
    fun speechParts(): AdvanceSpeechParts {
        // Codex: считаем все пикеты участка, включая начальный и конечный, в обоих направлениях.
        val length = (kotlin.math.abs(endIndex - startIndex) + 1) * 100
        val speedText = RussianLimitationWords.measure(speed, "километр", "километра", "километров")
        return AdvanceSpeechParts(
            speed = "Впереди ограничение скорости $speedText в час.",
            section = "На ${RussianLimitationWords.ordinal(startKm)} километре, " +
                "на ${RussianLimitationWords.ordinal(startPicket)} пикете. " +
                "Ограничение действует ${RussianLimitationWords.distance(length)}."
        )
    }
}

// Codex: в составном порядковом числительном склоняем только последнюю часть.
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
