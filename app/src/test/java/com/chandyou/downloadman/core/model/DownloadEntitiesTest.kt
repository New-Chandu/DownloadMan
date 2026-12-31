package com.chandyou.downloadman.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DownloadEntitiesTest {

    private fun baseInfo() = DownloadInfo(
        dirPath = "file:///tmp",
        url = "http://example.org",
        fileName = "example"
    )

    @Test
    fun withValidatedNumPieces_enforcesConstraints() {
        val info = baseInfo()
        assertThrows(IllegalArgumentException::class.java) {
            info.withValidatedNumPieces(0)
        }
        assertThrows(IllegalStateException::class.java) {
            info.copy(partialSupport = false).withValidatedNumPieces(3)
        }
        assertThrows(IllegalStateException::class.java) {
            info.copy(partialSupport = true, totalBytes = -1L).withValidatedNumPieces(3)
        }
        assertThrows(IllegalStateException::class.java) {
            info.copy(partialSupport = true, totalBytes = 0L).withValidatedNumPieces(3)
        }
        assertThrows(IllegalStateException::class.java) {
            info.copy(partialSupport = true, totalBytes = 2L).withValidatedNumPieces(3)
        }
    }

    @Test
    fun makePieces_alignsExactAndRemainderBytes() {
        val exact = baseInfo().copy(totalBytes = 3L).withValidatedNumPieces(3)
        val exactPieces = exact.makePieces()
        assertEquals(listOf(0L to 0L, 1L to 1L, 2L to 2L), exactPieces.map {
            exact.pieceStartPos(it) to exact.pieceEndPos(it)
        })

        val uneven = baseInfo().copy(totalBytes = 1024L).withValidatedNumPieces(15)
        val unevenPieces = uneven.makePieces()
        val expected = listOf(
            0L to 67L,
            68L to 135L,
            136L to 203L,
            204L to 271L,
            272L to 339L,
            340L to 407L,
            408L to 475L,
            476L to 543L,
            544L to 611L,
            612L to 679L,
            680L to 747L,
            748L to 815L,
            816L to 883L,
            884L to 951L,
            952L to 1023L
        )
        assertEquals(expected, unevenPieces.map { uneven.pieceStartPos(it) to uneven.pieceEndPos(it) })
    }
}
