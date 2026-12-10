package com.mikhail_ryumkin_r.my_gps_assistant.du61

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.ByteArrayOutputStream
import java.io.IOException

// # Кодекс: открываем выбранный PDF локально и передаём в разборщик координаты символов.
internal object Du61PdfReader {
    private const val MAX_FILE_SIZE = 8 * 1024 * 1024
    private const val MAX_PAGES = 100
    private const val MAX_GLYPHS = 500_000

    fun read(context: Context, uri: Uri): List<Du61Row> {
        PDFBoxResourceLoader.init(context.applicationContext)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Не удалось открыть PDF")
        val bytes = input.use {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_FILE_SIZE)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val loaded = try {
            PDDocument.load(bytes)
        } catch (e: NoClassDefFoundError) {
            // # Кодекс: PDF с неподдерживаемым шифрованием не останавливает приложение.
            throw IOException("Не удалось прочитать защищённый PDF", e)
        }
        return loaded.use { document ->
            require(!document.isEncrypted && document.numberOfPages in 1..MAX_PAGES)
            val reader = PositionReader()
            reader.getText(document)
            Du61Parser.readRows(reader.pages)
        }
    }

    private class PositionReader : PDFTextStripper() {
        val pages = mutableListOf<List<Du61Glyph>>()
        private var pageGlyphs = mutableListOf<Du61Glyph>()
        private var glyphCount = 0

        override fun processTextPosition(text: TextPosition) {
            require(++glyphCount <= MAX_GLYPHS)
            pageGlyphs.add(Du61Glyph(text.xDirAdj, text.yDirAdj, text.unicode))
        }

        override fun endPage(page: PDPage) {
            pages.add(pageGlyphs)
            pageGlyphs = mutableListOf()
            super.endPage(page)
        }
    }
}
