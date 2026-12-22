package ma.bendi.music.data

import java.text.Normalizer
import java.util.Locale

/** Règles pures (sans Android) : nom de fichier, recherche, exclusions, groupes de durée. */
object Rules {

    data class Parsed(val title: String, val artist: String?, val ambiguous: List<Pair<String, String>> = emptyList())

    private val EXT = Regex("\\.[A-Za-z0-9]{2,5}$")
    private val LEADING_NUM = Regex("^\\s*\\d{1,3}\\s*([._\\-)]\\s*|\\s+)")
    private val MENTION = Regex("^\\(?(live|remix|version|edit|acoustique|acoustic|remaster(ed)?|vol\\.?\\s*\\d+|\\d{4})\\b", RegexOption.IGNORE_CASE)
    private val GENERIC = Regex("^\\s*(<\\s*unknown\\s*>|unknown|inconnu|artiste inconnu|unknown artist|track\\s*\\d*|piste\\s*\\d*)\\s*$", RegexOption.IGNORE_CASE)

    fun validTag(v: String?): Boolean = !v.isNullOrBlank() && !GENERIC.matches(v)

    /** Interprète un nom de fichier. [known] contient les artistes (normalisés) connus par les tags ailleurs. */
    fun parseFileName(file: String, known: Set<String>): Parsed {
        var base = file.replace(EXT, "").replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        val withoutNum = base.replace(LEADING_NUM, "").trim()
        if (withoutNum.isNotEmpty()) base = withoutNum
        val parts = base.split(" - ").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return Parsed(base.ifEmpty { file }, null)
        val a = parts[0]
        val b = parts.subList(1, parts.size).joinToString(" - ")
        if (MENTION.containsMatchIn(b)) return Parsed("$a (${b.trim('(', ')')})", null)
        val na = norm(a); val nb = norm(b)
        if (na in known && nb !in known) return Parsed(b, a)
        if (nb in known && na !in known) return Parsed(a, b)
        // Ordre inconnu : convention la plus courante « Artiste - Titre », avec deux suggestions.
        return Parsed(b, a, ambiguous = listOf(b to a, a to b))
    }

    /** Normalisation pour la recherche : accents, tashkeel, tatweel, variantes d'alef. */
    fun norm(s: String?): String {
        if (s == null) return ""
        var x = Normalizer.normalize(s, Normalizer.Form.NFD)
        x = x.replace(Regex("[\\u0300-\\u036f]"), "")
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
            .replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
            .lowercase(Locale.ROOT)
            .replace(Regex("[_\\-.]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        return x
    }

    fun matches(query: String, vararg fields: String?): Boolean {
        val q = norm(query); if (q.isEmpty()) return false
        val words = q.split(' ')
        val hay = fields.joinToString(" ") { norm(it) }
        return words.all { hay.contains(it) }
    }

    // ---- Durées ----
    enum class DurGroup(val label: String) {
        A("De 2 à moins de 3 min"), B("De 3 à moins de 5 min"), C("De 5 à moins de 10 min"),
        D("De 10 à 20 min incluses"), E("Plus de 20 min"), U("Durée inconnue")
    }

    /** Durée minimale affichée : les morceaux plus courts sont cachés (notes vocales, extraits, bips). */
    const val MIN_MS = 120_000L

    /**
     * Durée connue et inférieure à 2 minutes. Une durée inconnue n'est jamais cachée, et une durée de moins
     * d'une seconde ne compte que si elle a été relue dans le fichier ([checked]) : Android en donne de fausses.
     */
    fun tooShort(ms: Long?, checked: Boolean = false): Boolean =
        ms != null && ms > 0 && ms < MIN_MS && (ms >= 1000 || checked)

    /** Durée donnée par Android qu'on revérifie dans le fichier : absente ou de moins d'une seconde. */
    fun suspectDuration(ms: Long?): Boolean = ms == null || ms < 1000

    fun durGroup(ms: Long?): DurGroup {
        if (ms == null || ms <= 0) return DurGroup.U
        val s = ms / 1000
        return when {
            s < 180 -> DurGroup.A
            s < 300 -> DurGroup.B
            s < 600 -> DurGroup.C
            s <= 1200 -> DurGroup.D
            else -> DurGroup.E
        }
    }

    // ---- Exclusions par segments de chemin ----
    enum class Excl(val label: String) {
        WHATSAPP("WhatsApp et WhatsApp Business"),
        RECORDER("Enregistrements du dictaphone"),
        CALLS("Enregistrements d’appels"),
        SYSTEM("Sonneries, alarmes, notifications"),
        SPOKEN("Podcasts et livres audio"),
        SHORT("Morceaux de moins de 2 minutes")
    }

    private val WA = setOf("whatsapp", "whatsapp business", "com.whatsapp", "com.whatsapp.w4b", "whatsapp audio",
        "whatsapp voice notes", "whatsapp business audio", "whatsapp business voice notes", "whatsapp documents", "whatsapp business documents", "com.whatsapp.w4b")
    private val REC = setOf("recordings", "recorder", "voice recorder", "voicerecorder", "sound recorder", "soundrecorder", "voice recordings", "enregistrements", "dictaphone")
    private val CALL = setOf("call", "calls", "call recordings", "callrecordings", "callrecord", "call recorder", "appels", "phonerecord")
    private val SYS = setOf("ringtones", "alarms", "notifications", "ui", "sonneries")

    /** Segment de chemin exclu, ou null. [relPath] = RELATIVE_PATH de MediaStore (ex. « Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/ »). */
    fun exclusionFor(relPath: String, flags: Flags = Flags()): Excl? {
        val segs = relPath.split('/').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        if (segs.any { it in WA }) return Excl.WHATSAPP
        if (segs.any { it in CALL }) return Excl.CALLS
        if (segs.any { it in REC } || flags.recording) return Excl.RECORDER
        if (flags.ringtone || flags.alarm || flags.notification || segs.any { it in SYS }) return Excl.SYSTEM
        if (flags.podcast || flags.audiobook || segs.any { it == "podcasts" || it == "audiobooks" }) return Excl.SPOKEN
        return null
    }

    data class Flags(
        val ringtone: Boolean = false, val alarm: Boolean = false, val notification: Boolean = false,
        val podcast: Boolean = false, val audiobook: Boolean = false, val recording: Boolean = false
    )

    fun fmt(ms: Long?): String {
        if (ms == null || ms <= 0) return "--:--"
        val s = ms / 1000; val h = s / 3600; val m = (s % 3600) / 60; val x = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, x) else "%d:%02d".format(m, x)
    }

    fun total(ms: Long): String {
        val mins = Math.round(ms / 60000.0); val h = mins / 60; val m = mins % 60
        return if (h > 0) "%d h %02d".format(h, m) else "$m min"
    }

    fun count(n: Int) = if (n > 1) "$n morceaux" else "$n morceau"
}
