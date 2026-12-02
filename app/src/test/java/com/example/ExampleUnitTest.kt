package com.example

import com.example.engine.ImageProcessor
import com.example.engine.PdfEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun parsePageRanges_parsesRangesAndSingles() {
        val pages = PdfEngine.parsePageRanges("1-3, 5", totalPages = 6)
        assertEquals(listOf(0, 1, 2, 4), pages)
    }

    @Test
    fun parsePageRanges_ignoresOutOfBounds() {
        val pages = PdfEngine.parsePageRanges("0, 2-4, 99", totalPages = 5)
        assertEquals(listOf(1, 2, 3), pages)
    }

    @Test
    fun defaultCorners_hasFourPoints() {
        assertEquals(4, ImageProcessor.defaultCorners().size)
        assertEquals(4, ImageProcessor.fullCorners().size)
    }
}
