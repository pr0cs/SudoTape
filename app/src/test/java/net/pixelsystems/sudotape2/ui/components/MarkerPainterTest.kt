package net.pixelsystems.sudotape2.ui.components

import androidx.compose.ui.graphics.Color
import net.pixelsystems.sudotape2.data.MarkerDefaults
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerPainterTest {

    @Test
    fun haloIsDarkRoundLightColoursAndLightRoundDarkOnes() {
        assertEquals(Color.Black, haloColor(MarkerDefaults.COLOR))
        assertEquals(Color.Black, haloColor(Color.Yellow))
        assertEquals(Color.White, haloColor(Color(0xFF0D47A1)))
    }

    @Test
    fun contrastRunsFromOneForTheSameColourToTwentyOneForBlackOnWhite() {
        assertEquals(1f, contrast(MarkerDefaults.COLOR, MarkerDefaults.COLOR), 0.001f)
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
        assertEquals(21f, contrast(Color.White, Color.Black), 0.01f)
    }
}
