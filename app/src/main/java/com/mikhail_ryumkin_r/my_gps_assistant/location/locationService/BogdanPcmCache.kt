package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import java.util.zip.ZipFile

internal class BogdanPcmCache(private val maxBytes: Int = 4 * 1024 * 1024) {
    private val clips = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
    internal var cachedBytes = 0
        private set

    fun get(name: String, load: () -> ByteArray): ByteArray {
        clips[name]?.let { return it }
        val pcm = load()
        if (pcm.size > maxBytes) return pcm
        val oldest = clips.entries.iterator()
        while (cachedBytes + pcm.size > maxBytes && oldest.hasNext()) {
            cachedBytes -= oldest.next().value.size
            oldest.remove()
        }
        clips[name] = pcm
        cachedBytes += pcm.size
        return pcm
    }

    fun render(
        text: String,
        archive: ZipFile,
        continuousKilometer: Pair<String, ByteArray>? = null,
    ): ByteArray {
        val names = archive.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toSet()
        return renderBogdanSpeech(text, names, continuousKilometer) { name ->
            get(name) { archive.getInputStream(archive.getEntry(name)).use { it.readBytes() } }
        }
    }
}
