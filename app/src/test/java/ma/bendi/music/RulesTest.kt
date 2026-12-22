package ma.bendi.music

import ma.bendi.music.data.Rules
import ma.bendi.music.data.Rules.DurGroup
import ma.bendi.music.data.Rules.Excl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private fun s(m: Int, sec: Int) = (m * 60L + sec) * 1000L

    @Test fun durations_boundaries() {
        assertEquals(DurGroup.A, Rules.durGroup(s(2, 59)))
        assertEquals(DurGroup.B, Rules.durGroup(s(3, 0)))
        assertEquals(DurGroup.B, Rules.durGroup(s(4, 59)))
        assertEquals(DurGroup.C, Rules.durGroup(s(5, 0)))
        assertEquals(DurGroup.C, Rules.durGroup(s(9, 59)))
        assertEquals(DurGroup.D, Rules.durGroup(s(10, 0)))
        assertEquals(DurGroup.D, Rules.durGroup(s(20, 0)))
        assertEquals(DurGroup.E, Rules.durGroup(s(20, 1)))
        assertEquals(DurGroup.U, Rules.durGroup(null))
        assertEquals(DurGroup.U, Rules.durGroup(0))
    }

    @Test fun whatsapp_excluded_by_segment() {
        assertEquals(Excl.WHATSAPP, Rules.exclusionFor("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/"))
        assertEquals(Excl.WHATSAPP, Rules.exclusionFor("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202651/"))
        assertEquals(Excl.WHATSAPP, Rules.exclusionFor("WhatsApp/Media/WhatsApp Audio/"))
        assertEquals(Excl.WHATSAPP, Rules.exclusionFor("Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Audio/"))
    }

    @Test fun word_inside_a_name_is_not_excluded() {
        assertNull(Rules.exclusionFor("Music/Chansons partagées sur WhatsAppMix/"))
        assertNull(Rules.exclusionFor("Music/Calligraphie sonore/"))
        assertNull(Rules.exclusionFor("Music/Oum Kalthoum/"))
        assertNull(Rules.exclusionFor("Download/"))
    }

    @Test fun other_exclusions() {
        assertEquals(Excl.CALLS, Rules.exclusionFor("Recordings/Call/"))
        assertEquals(Excl.RECORDER, Rules.exclusionFor("Recordings/Voice Recorder/"))
        assertEquals(Excl.SYSTEM, Rules.exclusionFor("Ringtones/"))
        assertEquals(Excl.SYSTEM, Rules.exclusionFor("Music/", Rules.Flags(notification = true)))
        assertEquals(Excl.SPOKEN, Rules.exclusionFor("Podcasts/"))
    }

    @Test fun filename_artist_dash_title() {
        val p = Rules.parseFileName("01 - Fairuz - Kifak Inta.mp3", emptySet())
        assertEquals("Kifak Inta", p.title); assertEquals("Fairuz", p.artist)
        assertEquals(2, p.ambiguous.size)
    }

    @Test fun filename_known_artist_decides_order() {
        val p = Rules.parseFileName("Enta Omri - Oum Kalthoum.mp3", setOf(Rules.norm("Oum Kalthoum")))
        assertEquals("Enta Omri", p.title); assertEquals("Oum Kalthoum", p.artist); assertTrue(p.ambiguous.isEmpty())
    }

    @Test fun filename_without_dash_is_title_only() {
        val p = Rules.parseFileName("Ya_Rayah.m4a", emptySet())
        assertEquals("Ya Rayah", p.title); assertNull(p.artist)
    }

    @Test fun filename_live_mention_stays_in_title() {
        val p = Rules.parseFileName("Bab El Bhar - Live.mp3", emptySet())
        assertNull(p.artist); assertTrue(p.title.contains("Live"))
    }

    @Test fun search_ignores_accents_and_arabic_marks() {
        assertTrue(Rules.matches("edith", "Édith Piaf"))
        assertTrue(Rules.matches("كلثوم", "أم كُلثوم"))
        assertTrue(Rules.matches("ام كلثوم", "أم كلثوم"))
        assertTrue(Rules.matches("cheb khaled", "Khaled", "Cheb_Khaled - Aicha.mp3"))
        assertFalse(Rules.matches("", "x"))
    }

    @Test fun formats() {
        assertEquals("3:05", Rules.fmt(s(3, 5)))
        assertEquals("1:02:03", Rules.fmt(s(62, 3)))
        assertEquals("7 h 27", Rules.total(s(447, 0)))
        assertEquals("2 morceaux", Rules.count(2)); assertEquals("1 morceau", Rules.count(1))
    }

    @Test fun tracks_under_two_minutes_are_too_short() {
        assertTrue(Rules.tooShort(s(1, 59)))
        assertTrue(Rules.tooShort(s(0, 8)))
        assertFalse(Rules.tooShort(s(2, 0)))
        assertFalse(Rules.tooShort(s(9, 8)))
        assertFalse(Rules.tooShort(null))
        assertFalse(Rules.tooShort(0))
        // Moins d'une seconde : douteux tant que la durée n'a pas été relue dans le fichier.
        assertFalse(Rules.tooShort(99))
        assertTrue(Rules.tooShort(99, checked = true))
        assertTrue(Rules.suspectDuration(null))
        assertTrue(Rules.suspectDuration(99))
        assertFalse(Rules.suspectDuration(s(0, 8)))
    }

    private fun ex(path: String, file: String, artist: String? = null, title: String? = null, f: Rules.Flags = Rules.Flags()) =
        Rules.exclusionFor(path, f, file, title, artist)

    @Test fun call_recording_folders() {
        for (p in listOf("TCCallRecordings/", "Recordings/TCCallRecordings/", "MIUI/sound_recorder/call_rec/", "Call Recordings/", "CallRecordings/",
            "Enregistrements d'appels/", "Enregistrements d’appels/", "ACRCalls/", "Music/تسجيل المكالمات/"))
            assertEquals(p, Excl.CALLS, ex(p, "Karim 20260101.m4a"))
    }

    @Test fun voice_folders() {
        for (p in listOf("Voice Memos/", "Mémos vocaux/", "Dictaphone/", "Recordings/Voice Recorder/", "Music/EasyVoiceRecorder/", "Notes vocales/"))
            assertEquals(p, Excl.RECORDER, ex(p, "Réunion.m4a"))
        assertEquals(Excl.WHATSAPP, ex("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202651/", "PTT-20261220-WA0003.opus"))
        assertEquals(Excl.MESSAGING, ex("Telegram/Telegram Audio/", "audio_2026-01-02_10-11-12.ogg"))
        assertEquals(Excl.MESSAGING, ex("Android/media/org.telegram.messenger/Telegram/Telegram Audio/", "4_5987654321.ogg"))
        assertEquals(Excl.MESSAGING, ex("Android/media/com.viber.voip/", "1234567.m4a"))
    }

    @Test fun recordings_recognised_by_name_anywhere() {
        assertEquals(Excl.CALLS, ex("Download/", "Enregistrement d'appel Karim_261220_101530.m4a"))
        assertEquals(Excl.CALLS, ex("Music/", "Call recording Sara.mp3"))
        assertEquals(Excl.WHATSAPP, ex("Download/", "PTT-20261220-WA0003.m4a"))
        assertEquals(Excl.RECORDER, ex("Download/", "Voix 001.m4a"))
        assertEquals(Excl.RECORDER, ex("Music/", "Recording_20260101_1200.mp3"))
        assertEquals(Excl.RECORDER, ex("Music/", "Nouvel enregistrement 4.m4a"))
        assertEquals(Excl.RECORDER, ex("Download/", "Mémo vocal du 3 mai.aac"))
        assertEquals(Excl.RECORDER, ex("Download/", "note.amr"))
    }

    @Test fun real_music_is_kept_whatever_the_format() {
        for (e in listOf("mp3", "m4a", "aac", "opus", "ogg", "flac")) assertNull(e, ex("Music/", "Enta Omri.$e"))
        for (n in listOf("Call Me Maybe.mp3", "Voice of an Angel.m4a", "The Recorder Song.mp3", "Memory.aac", "Appelle-moi.mp3", "1979.mp3",
            "Record.mp3", "Vocal Trance Mix.mp3", "Audio.mp3", "Notes.mp3", "Rec Room.mp3", "أغنية.mp3")) assertNull(n, ex("Download/", n))
        // Dans une messagerie : gardé s'il a un artiste ou un vrai nom de morceau.
        assertNull(ex("WhatsApp/Media/WhatsApp Audio/", "AUD-20261220-WA0007.mp3", artist = "Fairuz"))
        assertNull(ex("Telegram/Telegram Audio/", "Cheb Khaled - Aicha.mp3"))
        assertEquals(Excl.WHATSAPP, ex("WhatsApp/Media/WhatsApp Audio/", "AUD-20261220-WA0007.m4a"))
        // Dossier « Recordings » : un vrai artiste suffit, pas le nom d'une application d'enregistrement.
        assertNull(ex("Recordings/", "Live.m4a", artist = "Oum", f = Rules.Flags(recording = true)))
        assertEquals(Excl.RECORDER, ex("Recordings/", "Live.m4a", artist = "Voice Recorder"))
        assertEquals(Excl.RECORDER, ex("Recordings/", "Live.m4a", artist = "<unknown>"))
        // Un artiste renseigné prime sur un nom de fichier trompeur.
        assertNull(ex("Music/", "Voice 01.mp3", artist = "Alison Moyet"))
    }

    @Test fun manual_folder_includes_subfolders_only() {
        val m = setOf("external_primary|Music/Kids/", "external_primary|")
        assertTrue(Rules.inExcludedFolder("external_primary|Music/Kids/", m))
        assertTrue(Rules.inExcludedFolder("external_primary|Music/Kids/2025/", m))
        assertFalse(Rules.inExcludedFolder("external_primary|Music/Kids Club/", m))
        assertFalse(Rules.inExcludedFolder("external_primary|Download/", m))
        assertFalse(Rules.inExcludedFolder("1234-ABCD|Music/Kids/", m))
    }
}
