package com.mikhail_ryumkin_r.my_gps_assistant

import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemDu61PresetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.DialogDu61PreviewTitleBinding
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Du61ThemeTest {
    @Test
    fun longRouteNameWrapsWithoutEllipsisInNarrowPreview() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.Base_Theme_My_Gps_Assistant)
            val header = DialogDu61PreviewTitleBinding.inflate(LayoutInflater.from(context))
            val title = "Москва — Санкт-Петербург — длинное название пользовательского маршрута"
            header.routeTitle.text = title
            val width = (240 * context.resources.displayMetrics.density).toInt()
            header.root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            header.root.layout(0, 0, width, header.root.measuredHeight)
            val lines = checkNotNull(header.routeTitle.layout)
            assertTrue(lines.lineCount > 1)
            assertTrue((0 until lines.lineCount).all { lines.getEllipsisCount(it) == 0 })
            assertTrue(lines.getLineEnd(lines.lineCount - 1) == title.length)
        }
    }

    @Test
    fun presetTextRemainsReadableInBothThemesAndButtonStates() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            for (mode in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
                val context = instrumentation.targetContext
                val configuration = Configuration(context.resources.configuration)
                configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                val themed = ContextThemeWrapper(context.createConfigurationContext(configuration),
                    R.style.Base_Theme_My_Gps_Assistant)
                val card = ItemDu61PresetBinding.inflate(LayoutInflater.from(themed))
                val colors = checkNotNull(ContextCompat.getColorStateList(themed, R.color.du61_preview_button))
                assertNotNull(card.applyPreset.background)
                for (enabled in listOf(true, false)) {
                    card.applyPreset.isEnabled = enabled
                    val background = colors.getColorForState(card.applyPreset.drawableState, colors.defaultColor)
                    assertTrue(ColorUtils.calculateContrast(card.applyPreset.currentTextColor, background) >= 4.5)
                }
                assertNotNull(ContextCompat.getColorStateList(themed, R.color.screen_text_secondary))
                assertNotNull(ContextCompat.getColorStateList(themed, R.color.screen_text_tertiary))
            }
        }
    }
}
