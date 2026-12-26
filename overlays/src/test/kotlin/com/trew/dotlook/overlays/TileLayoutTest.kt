package com.trew.dotlook.overlays

import android.net.NetworkCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class TileLayoutTest {
    private val list = TileLayout.parse("WIFI:2,TORCH:1,NONSENSE:1,DND:2,TORCH:2,LOCK:x,broken")

    @Test fun parseSkipsUnknownAndDoubleTiles() = assertEquals("WIFI:2,TORCH:1,DND:2,LOCK:1", TileLayout.text(list))
    @Test fun rowsNeverOverflow() {
        assertEquals(listOf(3, 3), TileLayout.rows(list, 4).map { r -> r.sumOf { it.span } })
        for (columns in 1..6) assert(TileLayout.rows(list, columns).all { r -> r.sumOf { it.span } <= columns })
        assertEquals(emptyList<Any>(), TileLayout.rows(emptyList(), 4))
    }
    @Test fun moveKeepsAllTiles() {
        assertEquals("TORCH:1,DND:2,WIFI:2,LOCK:1", TileLayout.text(TileLayout.move(list, Tile.WIFI, Tile.DND)))
        assertEquals("LOCK:1,WIFI:2,TORCH:1,DND:2", TileLayout.text(TileLayout.move(list, Tile.LOCK, Tile.WIFI)))
        assertEquals(list, TileLayout.move(list, Tile.NFC, Tile.WIFI))
    }
    @Test fun speedAndBars() {
        assertEquals(listOf("0 K", "12 K", "1.5 M", "42 M"), listOf(10L, 12_300, 1_500_000, 42_000_000).map(::speed))
        assertEquals(listOf(0, 4, 4), listOf(-95, -50, NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED).map(::bars))
    }
}
