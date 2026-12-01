package net.pixelsystems.sudotape2.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectFileTest {

    private val markers = listOf(
        Marker(id = 1, start = Offset(10.5f, 20.25f), end = Offset(3000.125f, 1999.75f), unit = 4.641975f),
        // Every style field away from its default
        Marker(
            id = 2,
            start = Offset(0f, 0f),
            end = Offset(-12f, 4032f),
            unit = 0.37f,
            style = MarkerStyle(
                color = Color(0x802196F3),
                width = 1.333f,
                line = LineStyle.DASHED,
                startCap = EndCap.CIRCLE,
                endCap = EndCap.CONCAVE,
                labelSide = LabelSide.BELOW,
                labelDirection = LabelDirection.ALONG_LINE,
            ),
            value = "1200 mm, \"left\" frame",
        ),
    )

    private val project = ProjectFile(
        name = "27 Nov 2026, 14:05",
        createdAt = 1_795_825_386_335L,
        photos = listOf(
            StoredPhoto(file = "1.jpg", name = "Bedroom 2 window", markers = markers.map { it.toStored() }),
            // Taken in SudoTape and kept only here; measured later: no name and no markers yet
            StoredPhoto(file = "2.png", onlyHere = true),
        ),
    )

    @Test
    fun aProjectOfSeveralPhotosSurvivesTheRoundTrip() {
        val read = ProjectFile.fromJson(project.toJson())
        assertEquals(project, read)
        assertEquals(markers, read.photos[0].markers.mapIndexed { index, stored -> stored.toMarker(id = index + 1) })
    }

    @Test
    fun aPhotoFromBeforeOnlyHereExistedHasItsOriginalElsewhere() {
        val read = ProjectFile.fromJson("""{ "name": "Old", "createdAt": 1, "photos": [ { "file": "1.jpg" } ] }""")
        assertEquals(false, read.photos.single().onlyHere)
    }

    @Test
    fun theFileSaysItsFormatAndColoursAreHex() {
        val text = project.toJson()
        assertTrue(text, text.contains("\"format\": ${ProjectFile.FORMAT}"))
        assertTrue(text, text.contains("\"#FFFF5252\""))
        assertTrue(text, text.contains("\"#802196F3\""))
    }

    @Test
    fun aMarkersStyleIsOneObjectWithItsChoicesWrittenByName() {
        val text = project.toJson()
        assertTrue(text, text.contains("\"style\": {"))
        assertTrue(text, text.contains("\"line\": \"DASHED\""))
        assertTrue(text, text.contains("\"startCap\": \"CIRCLE\""))
        assertTrue(text, text.contains("\"endCap\": \"CONCAVE\""))
        assertTrue(text, text.contains("\"labelSide\": \"BELOW\""))
        assertTrue(text, text.contains("\"labelDirection\": \"ALONG_LINE\""))
    }

    @Test(expected = ProjectFileException::class)
    fun aMarkerInTheShapeBeforeTheResetIsRefused() {
        // As an unreleased build wrote it: width in photo pixels beside the unit, the style's fields loose, labelFlipped.
        // No such project was kept; a file like it counts as damaged, and is not quietly misread
        ProjectFile.fromJson(
            """
            {
                "format": 1,
                "name": "portrait",
                "createdAt": 1795883690722,
                "photos": [ { "file": "1.jpg", "markers": [ {
                    "startX": 274.0, "startY": 551.0, "endX": 319.0, "endY": 3055.0,
                    "width": 20.3, "color": "#FFFFEB3B", "value": "height", "unit": 4.64,
                    "line": "SOLID", "startCap": "CONCAVE", "endCap": "CONVEX", "labelFlipped": false
                } ] } ]
            }
            """.trimIndent(),
        )
    }

    @Test(expected = ProjectFileException::class)
    fun aDamagedFileFailsWithAReason() {
        ProjectFile.fromJson("""{ "name": "no creation date" }""")
    }

    @Test(expected = ProjectFileException::class)
    fun aFileFromANewerAppIsRefused() {
        ProjectFile.fromJson(project.copy(format = ProjectFile.FORMAT + 1).toJson())
    }

    @Test(expected = ProjectFileException::class)
    fun aBadColourFailsWithAReason() {
        val stored = markers[0].toStored()
        stored.copy(style = stored.style.copy(color = "red")).toMarker(id = 1)
    }
}
