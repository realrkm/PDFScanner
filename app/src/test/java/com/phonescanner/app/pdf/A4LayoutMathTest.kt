package com.phonescanner.app.pdf

import com.phonescanner.app.model.A4Orientation
import org.junit.Assert.assertEquals
import org.junit.Test

class A4LayoutMathTest {

    @Test
    fun a4Orientation_dimensionsAre300DpiAndStandardPoints() {
        assertEquals(2480, A4Orientation.PORTRAIT.dpi300Width)
        assertEquals(3508, A4Orientation.PORTRAIT.dpi300Height)
        assertEquals(595, A4Orientation.PORTRAIT.pdfPointWidth)
        assertEquals(842, A4Orientation.PORTRAIT.pdfPointHeight)

        assertEquals(3508, A4Orientation.LANDSCAPE.dpi300Width)
        assertEquals(2480, A4Orientation.LANDSCAPE.dpi300Height)
        assertEquals(842, A4Orientation.LANDSCAPE.pdfPointWidth)
        assertEquals(595, A4Orientation.LANDSCAPE.pdfPointHeight)
    }

    @Test
    fun effectiveDimensions_swapsWidthAndHeightOn90And270() {
        assertEquals(1000 to 2000, A4LayoutMath.effectiveDimensions(1000, 2000, 0))
        assertEquals(2000 to 1000, A4LayoutMath.effectiveDimensions(1000, 2000, 90))
        assertEquals(1000 to 2000, A4LayoutMath.effectiveDimensions(1000, 2000, 180))
        assertEquals(2000 to 1000, A4LayoutMath.effectiveDimensions(1000, 2000, 270))
        assertEquals(1000 to 2000, A4LayoutMath.effectiveDimensions(1000, 2000, 360))
    }

    @Test
    fun calculateFitRect_fitsPortraitImageIntoA4PortraitCentered() {
        val rect = A4LayoutMath.calculateFitRect(
            imageWidth = 1000,
            imageHeight = 2000,
            rotationDegrees = 0,
            canvasWidth = 2480f,
            canvasHeight = 3508f
        )

        // Height-constrained: scale = 3508 / 2000 = 1.754 -> width = 1754, height = 3508
        assertEquals(3508f, rect.height, 0.5f)
        assertEquals(1754f, rect.width, 0.5f)
        assertEquals((2480f - 1754f) / 2f, rect.left, 0.5f)
        assertEquals(0f, rect.top, 0.5f)
    }

    @Test
    fun calculateFitRect_fitsRotatedImageIntoA4LandscapeCentered() {
        val rect = A4LayoutMath.calculateFitRect(
            imageWidth = 1000,
            imageHeight = 2000,
            rotationDegrees = 90,
            canvasWidth = 3508f,
            canvasHeight = 2480f
        )

        // After 90 deg rotation, effective is 2000x1000 (2:1) inside 3508x2480
        // Width-constrained: scale = 3508 / 2000 = 1.754 -> width = 3508, height = 1754
        assertEquals(3508f, rect.width, 0.5f)
        assertEquals(1754f, rect.height, 0.5f)
        assertEquals(0f, rect.left, 0.5f)
        assertEquals((2480f - 1754f) / 2f, rect.top, 0.5f)
    }
}
