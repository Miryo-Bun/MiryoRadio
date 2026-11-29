package org.miryolove.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.miryolove.radio.data.RadioStation

class StationNavigationTest {
    private val stations = (1L..3L).map { RadioStation(it, "Radio $it", "https://example.com/$it") }

    @Test fun navigatesInBothDirectionsAndWraps() {
        assertEquals(stations[1], adjacentStation(stations, 1L, 1))
        assertEquals(stations[0], adjacentStation(stations, 2L, -1))
        assertEquals(stations[0], adjacentStation(stations, 3L, 1))
        assertEquals(stations[2], adjacentStation(stations, 1L, -1))
    }

    @Test fun handlesNoSelectionAndSmallLibraries() {
        assertEquals(stations.first(), adjacentStation(stations, null, 1))
        assertEquals(stations.last(), adjacentStation(stations, null, -1))
        assertNull(adjacentStation(stations.take(1), 1L, 1))
        assertNull(adjacentStation(emptyList(), null, -1))
    }
}
