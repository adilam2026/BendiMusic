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
        WHATSAPP("Vocaux et audios WhatsApp"),
        MESSAGING("Vocaux Telegram et autres messageries"),
        RECORDER("Dictaphone et mémos vocaux"),
        CALLS("Enregistrements d’appels"),
        SYSTEM("Sonneries, alarmes, notifications"),
        SPOKEN("Podcasts et livres audio"),
        SHORT("Morceaux de moins de 2 minutes")
    }

    /** Comparaison de noms de dossiers : sans accents, espaces, tirets ni majuscules. */
    private fun compact(s: String) = norm(s).filter { it.isLetterOrDigit() }

    // Dossiers dédiés aux enregistrements : tout leur contenu est exclu, quel que soit le nom des fichiers.
    private val CALL_EXACT = setOf("call", "calls", "appels", "phonerecord", "phonerecords", "acrcalls")
    private val CALL_PART = listOf("callrec", "callsrec", "recordedcall", "enregistrementdappel", "enregistrementsdappel", "enregistrementappel",
        "enregistrementsappel", "enregistrementdesappel", "enregistrementsdesappel", "appelsenregistres", "مكالم")
    private val VOICE_PART = listOf("voicenote", "voicememo", "voicerec", "soundrec", "audiorecorder", "voicemessage", "videonote",
        "messagevocal", "messagesvoca", "memovocal", "memosvoca", "notevocale", "notesvocales", "enregistreurvocal", "enregistrementvocal",
        "enregistrementsvoca", "dictaphone", "ملاحظاتصوتيه", "رسائلصوتيه", "تسجيلاتصوتيه", "مسجلالصوت")

    // Dossiers mélangés : on y trouve des vocaux et de vrais morceaux, le fichier lui-même décide.
    private val REC = setOf("recordings", "recording", "recorder", "enregistrements", "تسجيلات")
    private val WA = setOf("whatsapp", "whatsappbusiness", "comwhatsapp", "comwhatsappw4b", "whatsappaudio", "whatsappbusinessaudio",
        "whatsappdocuments", "whatsappbusinessdocuments")
    private val MSG = setOf("telegram", "telegramaudio", "telegramdocuments", "telegramfiles", "orgtelegrammessenger", "orgtelegrammessengerweb",
        "orgtelegramplus", "orgthunderdogchallegram", "orgthoughtcrimesecuresms", "messenger", "comfacebookorca", "viber", "comvibervoip",
        "comimoandroidimoim", "jpnaverlineandroid", "wechat", "weixin", "comtencentmm", "comskyperaider", "comdiscord", "comsnapchatandroid",
        "cominstagramandroid", "chthreemaapp", "comkakaotalk", "comgoogleandroidappsmessaging", "comsamsungandroidmessaging")
    private val SYS = setOf("ringtones", "alarms", "notifications", "ui", "sonneries")

    // Noms de fichiers donnés par les applications d'enregistrement et de messagerie.
    private val CALL_NAME = Regex("^(call[ _-]?rec(ord(ing)?)?s?\\b|call[ _-]\\+?\\d{6,}|(enregistrement|enreg)s?[ _-]+(d[’' _]?)?appel|appel[ _-]+(avec|de|du|vers|entrant|sortant)\\b.*\\d{6})", RegexOption.IGNORE_CASE)
    private val WA_NAME = Regex("^PTT-\\d{8}-WA\\d+", RegexOption.IGNORE_CASE)
    private val VOICE_NAME = Regex("^((voice|voix|vocal|m[ée]mo|memo|recording|enregistrement|audio[ _-]?record(ing)?|rec|dictaphone)[ _-]*(\\(?\\d[\\d _.:()-]*)|" +
        "(nouvel|new)[ _-]+(enregistrement|recording)\\b.*|(voice[ _-]?(memo|note|message|record(ing|er)?)|(m[ée]mo|message|note)s?[ _-]+voca(l|le|ux|les))\\b.*|" +
        "audio_\\d{4}-\\d{2}-\\d{2}.*)$", RegexOption.IGNORE_CASE)
    private val GENERIC_FILE = Regex("^(AUD|PTT|audio|voice|file|doc|document|msg|media)?[ _-]*[\\d _.:()@-]*(WA\\d+)?[ _.()\\d-]*$", RegexOption.IGNORE_CASE)
    private val VOICE_EXT = setOf("amr", "awb", "3gp", "3gpp", "qcp")
    private val CHAT_EXT = VOICE_EXT + setOf("opus", "ogg", "oga")

    /** Un artiste crédible : ni vide, ni « inconnu », ni le nom d'une application d'enregistrement ou de messagerie. */
    fun realArtist(artist: String?): Boolean {
        if (!validTag(artist)) return false
        val a = compact(artist!!)
        return a.isNotEmpty() && a !in REC && a !in WA && a !in MSG && CALL_PART.none { it in a } && VOICE_PART.none { it in a }
    }

    /**
     * Raison d'exclure un fichier, ou null. Jamais sur le seul format (MP3, M4A, AAC…). Dans l'ordre :
     * 1. dossier dédié aux appels, vocaux ou mémos : exclu ;
     * 2. artiste renseigné dans les étiquettes : c'est de la musique, gardé (même dans WhatsApp ou Telegram) ;
     * 3. nom de fichier typique d'un enregistrement : exclu, où qu'il soit ;
     * 4. dossier de messagerie ou d'enregistrement : exclu, sauf morceau de messagerie avec un vrai nom.
     * Sans [fileName], on juge le dossier seul.
     */
    fun exclusionFor(relPath: String, flags: Flags = Flags(), fileName: String? = null, tagTitle: String? = null, tagArtist: String? = null): Excl? {
        val segs = relPath.split('/').map { compact(it) }.filter { it.isNotEmpty() }
        val inWa = segs.any { it in WA || it.startsWith("whatsappvoice") || it.startsWith("whatsappbusinessvoice") }
        val inMsg = segs.any { it in MSG }
        if (segs.any { s -> s in CALL_EXACT || CALL_PART.any { it in s } }) return Excl.CALLS
        if (segs.any { s -> VOICE_PART.any { it in s } }) return if (inWa) Excl.WHATSAPP else if (inMsg) Excl.MESSAGING else Excl.RECORDER
        if (flags.ringtone || flags.alarm || flags.notification || segs.any { it in SYS }) return Excl.SYSTEM
        if (flags.podcast || flags.audiobook || segs.any { it == "podcasts" || it == "audiobooks" }) return Excl.SPOKEN

        if (realArtist(tagArtist)) return null
        val inRec = flags.recording || segs.any { it in REC }
        if (fileName != null) {
            val base = fileName.replace(EXT, "").trim()
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (CALL_NAME.containsMatchIn(base)) return Excl.CALLS
            if (WA_NAME.containsMatchIn(base)) return Excl.WHATSAPP
            if (VOICE_NAME.matches(base) || ext in VOICE_EXT) return if (inWa) Excl.WHATSAPP else if (inMsg) Excl.MESSAGING else Excl.RECORDER
            if ((inWa || inMsg) && !inRec) {
                val named = !GENERIC_FILE.matches(base) || (validTag(tagTitle) && !GENERIC_FILE.matches(tagTitle!!))
                if (named && ext !in CHAT_EXT) return null
            }
        }
        if (inWa) return Excl.WHATSAPP
        if (inMsg) return Excl.MESSAGING
        if (inRec) return Excl.RECORDER
        return null
    }

    /** Dossier exclu à la main : le dossier choisi et ses sous-dossiers. [id] = « volume|chemin/ ». */
    fun inExcludedFolder(id: String, excluded: Set<String>): Boolean =
        excluded.any { id == it || (it.endsWith("/") && id.startsWith(it)) }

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
