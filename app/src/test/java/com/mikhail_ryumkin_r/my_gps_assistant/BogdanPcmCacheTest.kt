package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.BogdanPcmCache
import org.junit.Assert.assertEquals
import org.junit.Test

class BogdanPcmCacheTest {
    @Test
    fun keepsRecentlyUsedClipsAndSkipsCachingOversizedClips() {
        val cache = BogdanPcmCache(maxBytes = 10)
        var loads = 0
        fun get(name: String, size: Int = 4) = cache.get(name) {
            loads++
            ByteArray(size)
        }

        assertEquals(0, cache.cachedBytes)
        get("one")
        get("two")
        get("one")
        get("three")
        assertEquals(8, cache.cachedBytes)
        get("one")
        assertEquals(3, loads)
        get("two")
        assertEquals(4, loads)
        assertEquals(12, get("large", 12).size)
        assertEquals(8, cache.cachedBytes)
    }
}
