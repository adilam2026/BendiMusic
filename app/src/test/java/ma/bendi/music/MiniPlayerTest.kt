package ma.bendi.music

import ma.bendi.music.data.MiniRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerTest {
    @Test fun shown_only_with_a_track_and_not_closed() {
        assertTrue(MiniRules.visible("t1", closed = false))   // lecture ou pause : il reste
        assertFalse(MiniRules.visible("t1", closed = true))   // fermé par la croix ou le balayage
        assertFalse(MiniRules.visible(null, closed = false))  // aucun morceau : pas de place prise
    }

    @Test fun swipe_closes_past_threshold_or_on_fling() {
        val w = 1000f
        assertFalse(MiniRules.dismissed(200f, w))
        assertTrue(MiniRules.dismissed(400f, w))
        assertTrue(MiniRules.dismissed(-400f, w))            // vers la gauche aussi
        assertTrue(MiniRules.dismissed(150f, w, 2500f))      // balayage rapide
        assertFalse(MiniRules.dismissed(50f, w, 2500f))      // simple effleurement
        assertFalse(MiniRules.dismissed(400f, 0f))           // largeur inconnue
    }

    @Test fun position_kept_when_closing() {
        assertEquals(90_000L, MiniRules.posToKeep(90_000L, 200_000L))
        assertEquals(0L, MiniRules.posToKeep(3_000L, 200_000L))      // tout début
        assertEquals(0L, MiniRules.posToKeep(197_000L, 200_000L))    // presque fini
        assertEquals(60_000L, MiniRules.posToKeep(60_000L, 0L))      // durée inconnue
    }

    @Test fun resume_from_home_after_closing() {
        val long = mapOf("long" to 1_500_000L)
        assertEquals(90_000L, MiniRules.resumeAt("t1", emptyMap(), "t1", 90_000L))
        assertEquals(0L, MiniRules.resumeAt("t2", emptyMap(), "t1", 90_000L))
        assertEquals(1_500_000L, MiniRules.resumeAt("long", long, "t1", 90_000L)) // reprise des morceaux longs inchangée
        assertEquals(0L, MiniRules.resumeAt("t1", emptyMap(), null, 0L))
    }
}
