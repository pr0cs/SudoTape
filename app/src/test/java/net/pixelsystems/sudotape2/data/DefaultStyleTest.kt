package net.pixelsystems.sudotape2.data

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultStyleTest {

    @Test
    fun aStyleSurvivesBeingStored() {
        val style = MarkerStyle(
            color = Color(0xFF00E676),
            width = 4.5f,
            line = LineStyle.DASHED,
            startCap = EndCap.CIRCLE,
            endCap = EndCap.CONCAVE,
            labelSide = LabelSide.BELOW,
            labelDirection = LabelDirection.ALONG_LINE,
        )
        assertEquals(style, styleFromJson(styleToJson(style)))
    }

    @Test
    fun nothingStoredMeansNoDefault() {
        assertNull(styleFromJson(null))
    }

    @Test
    fun aStyleThatCantBeReadMeansNoDefault() {
        assertNull(styleFromJson("not json"))
        // A colour that isn't #AARRGGBB
        assertNull(styleFromJson(styleToJson(MarkerStyle()).replace("#FFFF5252", "red")))
        // A field this app doesn't know, as a newer app might write
        assertNull(styleFromJson(styleToJson(MarkerStyle()).replace("{", "{\"glow\":true,")))
    }
}
