package com.phonescanner.app.pdf

import com.phonescanner.app.model.A4Orientation
import org.junit.Assert.assertEquals
import org.junit.Test

class AnnotationCoordinateTest {

    @Test
    fun mapImageBoxToNormalizedSheet_portraitExactAspectMatch() {
        val region = PageTextRecognizer.mapImageBoxToNormalizedSheet(
            text = "Invoice #1042",
            boxLeft = 248,
            boxTop = 351,
            boxRight = 1240,
            boxBottom = 702,
            uprightImageWidth = 2480,
            uprightImageHeight = 3508,
            orientation = A4Orientation.PORTRAIT
        )

        assertEquals("Invoice #1042", region.text)
        assertEquals(0.1f, region.left, 0.001f)
        assertEquals(351f / 3508f, region.top, 0.001f)
        assertEquals(0.4f, region.width, 0.001f)
        assertEquals(351f / 3508f, region.height, 0.001f)
    }

    @Test
    fun mapImageBoxToNormalizedSheet_landscapeExactAspectMatch() {
        val region = PageTextRecognizer.mapImageBoxToNormalizedSheet(
            text = "Total Due",
            boxLeft = 351,
            boxTop = 248,
            boxRight = 1754,
            boxBottom = 496,
            uprightImageWidth = 3508,
            uprightImageHeight = 2480,
            orientation = A4Orientation.LANDSCAPE
        )

        assertEquals("Total Due", region.text)
        assertEquals(351f / 3508f, region.left, 0.001f)
        assertEquals(0.1f, region.top, 0.001f)
        assertEquals(1403f / 3508f, region.width, 0.001f)
        assertEquals(0.1f, region.height, 0.001f)
    }

    @Test
    fun mapImageBoxToNormalizedSheet_portraitLetterboxesWideImage() {
        // Wide 2000x1000 image placed on Portrait A4 (2480x3508):
        // drawnWidth = 2480, drawnHeight = 1240, topMargin = (3508 - 1240) / 2 = 1134
        val region = PageTextRecognizer.mapImageBoxToNormalizedSheet(
            text = "Wide Line",
            boxLeft = 0,
            boxTop = 0,
            boxRight = 2000,
            boxBottom = 1000,
            uprightImageWidth = 2000,
            uprightImageHeight = 1000,
            orientation = A4Orientation.PORTRAIT
        )

        assertEquals(0f, region.left, 0.001f)
        assertEquals(1134f / 3508f, region.top, 0.001f)
        assertEquals(1f, region.width, 0.001f)
        assertEquals(1240f / 3508f, region.height, 0.001f)
    }

    @Test
    fun mapImageBoxToNormalizedSheet_landscapePillarboxesTallImage() {
        // Tall 1000x2000 image placed on Landscape A4 (3508x2480):
        // drawnHeight = 2480, drawnWidth = 1240, leftMargin = (3508 - 1240) / 2 = 1134
        val region = PageTextRecognizer.mapImageBoxToNormalizedSheet(
            text = "Tall Line",
            boxLeft = 0,
            boxTop = 0,
            boxRight = 1000,
            boxBottom = 2000,
            uprightImageWidth = 1000,
            uprightImageHeight = 2000,
            orientation = A4Orientation.LANDSCAPE
        )

        assertEquals(1134f / 3508f, region.left, 0.001f)
        assertEquals(0f, region.top, 0.001f)
        assertEquals(1240f / 3508f, region.width, 0.001f)
        assertEquals(1f, region.height, 0.001f)
    }

    @Test
    fun mapImageBoxToNormalizedSheet_clampsOutOfBoundsCoordinates() {
        val region = PageTextRecognizer.mapImageBoxToNormalizedSheet(
            text = "Edge Text",
            boxLeft = -50,
            boxTop = -20,
            boxRight = 3000,
            boxBottom = 4000,
            uprightImageWidth = 2480,
            uprightImageHeight = 3508,
            orientation = A4Orientation.PORTRAIT
        )

        assertEquals(0f, region.left, 0.001f)
        assertEquals(0f, region.top, 0.001f)
        assertEquals(1f, region.width, 0.001f)
        assertEquals(1f, region.height, 0.001f)
    }
}
