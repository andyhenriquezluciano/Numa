package dev.sfg.numa.mobile.ui.screens

import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.TransitionMarker
import org.junit.Assert.assertEquals
import org.junit.Test

class MixTracksTest {
    @Test fun findsFirstOfEachTrackRegardlessOfQueueOrder() {
        val current = Track("now", "Current", "A")
        val next = Track("next", "Incoming", "B")
        val old = Track("old", "Outgoing", "A")
        val marker = TransitionMarker("old", 1, 2, "equal_power", "next")
        val queue = listOf(next, next.copy(title = "Repeat"), current, old)
        assertEquals(next to old, mixTracks(queue, marker, current))
        assertEquals(null to current, mixTracks(queue, null, current))
        assertEquals(null to current, mixTracks(emptyList(), marker, current))
        assertEquals(old to old, mixTracks(queue, marker.copy(incomingTrackId = "old"), current))
    }
}
