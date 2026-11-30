package com.example

import com.example.data.model.PresenceHelper
import com.example.data.model.VibeProfile
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ExampleUnitTest {

    @Test
    fun presenceHelper_reportsOnlineOnlyWhenFlagTrueAndHeartbeatFresh() {
        val now = 1_700_000_000_000L
        assertTrue(PresenceHelper.isEffectivelyOnline(true, now - 15_000L, now))
        assertTrue(PresenceHelper.isEffectivelyOnline(true, now - 89_000L, now))
        // Stale heartbeat (> 90s) must NOT appear permanently online
        assertFalse(PresenceHelper.isEffectivelyOnline(true, now - 95_000L, now))
        // Explicitly offline is always false
        assertFalse(PresenceHelper.isEffectivelyOnline(false, now - 5_000L, now))
    }

    @Test
    fun presenceHelper_formatsOnlineAndLastSeenAccurately() {
        val now = 1_700_000_000_000L
        assertEquals("Online", PresenceHelper.formatPresenceStatus(true, now - 5_000L, now))
        assertEquals("Last seen just now", PresenceHelper.formatPresenceStatus(false, now - 20_000L, now))
        assertEquals("Last seen 5m ago", PresenceHelper.formatPresenceStatus(false, now - 5 * 60_000L, now))
        assertEquals("Last seen 3h ago", PresenceHelper.formatPresenceStatus(false, now - 3 * 3_600_000L, now))
        assertEquals("Offline", PresenceHelper.formatPresenceStatus(false, 0L, now))
    }

    @Test
    fun vibeProfile_deactivatedIsAlwaysOffline() {
        val now = 1_700_000_000_000L
        val activeProfile = VibeProfile(
            id = "p1",
            isOnline = true,
            lastSeenAtMillis = now - 10_000L,
            isDeactivated = false
        )
        val deactivatedProfile = activeProfile.copy(isDeactivated = true)

        assertTrue(activeProfile.isCurrentlyOnline(now))
        assertEquals("Online", activeProfile.formattedPresence(now))
        assertFalse(deactivatedProfile.isCurrentlyOnline(now))
        assertEquals("Offline", deactivatedProfile.formattedPresence(now))
    }

    @Test
    fun presenceHelper_formatsMessageTimestamp() {
        val ts = Timestamp(Date(1_700_000_000_000L))
        val formatted = PresenceHelper.formatMessageTime(ts)
        assertTrue("Expected HH:mm formatted timestamp, got '$formatted'", formatted.matches(Regex("\\d{2}:\\d{2}")))
        assertEquals("", PresenceHelper.formatMessageTime(null))
    }
}
