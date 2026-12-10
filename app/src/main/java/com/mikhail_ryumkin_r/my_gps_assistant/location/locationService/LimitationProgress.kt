package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

// # Кодекс: начало и конец ограничения используют те же границы пикета, что и озвучивание.
internal fun limitationPicketEdge(km: Int, picket: Int, upperEdge: Boolean): Int =
    (km - 1) * 1000 + (picket - 1) * 100 + if (upperEdge) 99 else 1

internal fun limitationProgressPercent(
    distance: Float,
    startKm: Int,
    startPicket: Int,
    endKm: Int,
    endPicket: Int,
    oddDirection: Boolean,
    trainClearanceMeters: Float
): Int {
    if (!distance.isFinite() || startKm !in 1..10000 || endKm !in 1..10000 ||
        startPicket !in 1..10 || endPicket !in 1..10 ||
        !trainClearanceMeters.isFinite() || trainClearanceMeters < 0f
    ) return 0

    val start = limitationPicketEdge(startKm, startPicket, upperEdge = oddDirection)
    val end = limitationPicketEdge(endKm, endPicket, upperEdge = !oddDirection)
    val length = if (oddDirection) start - end else end - start
    if (length <= 0) return 0

    val covered = if (oddDirection) start - distance else distance - start
    // # Кодекс: прогресс завершается, когда голова прошла конец участка ещё на длину состава с запасом.
    val distanceUntilTailClears = length + trainClearanceMeters
    return (covered / distanceUntilTailClears).coerceIn(0f, 1f).times(100).toInt()
}
