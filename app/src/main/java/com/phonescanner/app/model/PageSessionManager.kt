package com.phonescanner.app.model

/**
 * Pure state transformations for managing an ordered list of [ScannedPage] items.
 */
object PageSessionManager {

    fun appendPages(
        current: List<ScannedPage>,
        newPages: List<ScannedPage>
    ): List<ScannedPage> = current + newPages

    fun removePage(
        current: List<ScannedPage>,
        pageId: String
    ): List<ScannedPage> = current.filterNot { it.id == pageId }

    fun rotatePage90(
        current: List<ScannedPage>,
        pageId: String
    ): List<ScannedPage> = current.map { page ->
        if (page.id == pageId) {
            page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
        } else {
            page
        }
    }

    /**
     * Moves the page with [pageId] by [delta] positions (-1 = earlier, +1 = later).
     */
    fun movePage(
        current: List<ScannedPage>,
        pageId: String,
        delta: Int
    ): List<ScannedPage> {
        val index = current.indexOfFirst { it.id == pageId }
        if (index == -1) return current
        val targetIndex = (index + delta).coerceIn(0, current.lastIndex)
        if (targetIndex == index) return current

        val mutable = current.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIndex, item)
        return mutable
    }

    /**
     * Replaces the annotations list on the page with [pageId].
     */
    fun updatePageAnnotations(
        current: List<ScannedPage>,
        pageId: String,
        annotations: List<PageAnnotation>
    ): List<ScannedPage> = current.map { page ->
        if (page.id == pageId) page.copy(annotations = annotations) else page
    }
}
