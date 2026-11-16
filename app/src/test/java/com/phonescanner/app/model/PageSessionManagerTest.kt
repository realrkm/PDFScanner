package com.phonescanner.app.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PageSessionManagerTest {

    private fun page(id: String, rotation: Int = 0) = ScannedPage(
        id = id,
        imageFile = File("page_$id.jpg"),
        rotationDegrees = rotation
    )

    @Test
    fun appendPages_addsNewPagesToEnd() {
        val initial = listOf(page("1"), page("2"))
        val appended = PageSessionManager.appendPages(initial, listOf(page("3"), page("4")))

        assertEquals(listOf("1", "2", "3", "4"), appended.map { it.id })
    }

    @Test
    fun removePage_removesMatchingPageOnly() {
        val initial = listOf(page("1"), page("2"), page("3"))
        val updated = PageSessionManager.removePage(initial, "2")

        assertEquals(listOf("1", "3"), updated.map { it.id })
    }

    @Test
    fun rotatePage90_cyclesThrough360Degrees() {
        var pages = listOf(page("1", 0), page("2", 0))
        pages = PageSessionManager.rotatePage90(pages, "1")
        assertEquals(90, pages[0].rotationDegrees)
        assertEquals(0, pages[1].rotationDegrees)

        pages = PageSessionManager.rotatePage90(pages, "1")
        assertEquals(180, pages[0].rotationDegrees)

        pages = PageSessionManager.rotatePage90(pages, "1")
        assertEquals(270, pages[0].rotationDegrees)

        pages = PageSessionManager.rotatePage90(pages, "1")
        assertEquals(0, pages[0].rotationDegrees)
    }

    @Test
    fun movePage_reordersWithinBounds() {
        val initial = listOf(page("1"), page("2"), page("3"))

        val movedLeft = PageSessionManager.movePage(initial, "2", -1)
        assertEquals(listOf("2", "1", "3"), movedLeft.map { it.id })

        val movedPastStart = PageSessionManager.movePage(movedLeft, "2", -1)
        assertEquals(listOf("2", "1", "3"), movedPastStart.map { it.id })

        val movedRight = PageSessionManager.movePage(initial, "2", 1)
        assertEquals(listOf("1", "3", "2"), movedRight.map { it.id })
    }
}
