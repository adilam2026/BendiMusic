package ma.bendi.music.data

import org.json.JSONArray
import org.json.JSONObject

/** Un fichier audio trouvé sur le téléphone. [key] reste stable entre deux analyses. */
data class Track(
    val key: String,
    val uri: String,
    val volume: String,
    val relPath: String,
    val fileName: String,
    val tagTitle: String?,
    val tagArtist: String?,
    val durationMs: Long?,
    val albumId: Long?,
    val size: Long,
    val modified: Long,
    val isMusic: Boolean,
    val excl: Rules.Excl?,
    val fromFolder: Boolean = false,
    /** Durée relue dans le fichier lui-même (Android ne la donnait pas, ou une valeur fausse). */
    val durChecked: Boolean = false,
) {
    val sd: Boolean get() = volume != "external_primary" && !fromFolder
    val folderId: String get() = "$volume|$relPath"

    fun toJson(): JSONObject = JSONObject().apply {
        put("k", key); put("u", uri); put("v", volume); put("p", relPath); put("f", fileName)
        put("t", tagTitle ?: JSONObject.NULL); put("a", tagArtist ?: JSONObject.NULL)
        put("d", durationMs ?: -1L); put("al", albumId ?: -1L); put("s", size); put("m", modified)
        put("im", isMusic); put("x", excl?.name ?: JSONObject.NULL); put("ff", fromFolder); put("dc", durChecked)
    }

    companion object {
        fun fromJson(o: JSONObject) = Track(
            key = o.getString("k"), uri = o.getString("u"), volume = o.getString("v"), relPath = o.getString("p"),
            fileName = o.getString("f"),
            tagTitle = if (o.isNull("t")) null else o.getString("t"),
            tagArtist = if (o.isNull("a")) null else o.getString("a"),
            durationMs = o.optLong("d", -1).takeIf { it > 0 }, albumId = o.optLong("al", -1).takeIf { it >= 0 },
            size = o.optLong("s"), modified = o.optLong("m"), isMusic = o.optBoolean("im", true),
            excl = if (o.isNull("x")) null else runCatching { Rules.Excl.valueOf(o.getString("x")) }.getOrNull(),
            fromFolder = o.optBoolean("ff", false),
            durChecked = o.optBoolean("dc", false),
        )

        fun listToJson(l: List<Track>) = JSONArray().apply { l.forEach { put(it.toJson()) } }.toString()
        fun listFromJson(s: String): List<Track> {
            val a = JSONArray(s); return (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }
    }
}

enum class Source { CORRECTION, TAG, FILE }

data class Info(val title: String, val artist: String?, val source: Source, val ambiguous: List<Pair<String, String>>)

data class Folder(val id: String, val name: String, val parent: String, val sd: Boolean, val tracks: List<Track>, val homonym: Boolean)

data class ArtistGroup(val name: String?, val tracks: List<Track>) { val label get() = name ?: "Artiste inconnu" }

/** Un dossier écarté automatiquement : raison principale et nombre de fichiers. */
data class AutoFolder(val id: String, val reason: Rules.Excl, val count: Int, val total: Int)

/** Un dossier du téléphone qui contient de l'audio, pour la liste « Exclure un dossier ». */
data class AnyFolder(val id: String, val count: Int)

fun folderPath(id: String): String {
    val vol = id.substringBefore('|'); val p = id.substringAfter('|').trimEnd('/').replace("/", " › ")
    val where = when (vol) { "external_primary" -> ""; "folder" -> "Dossier ajouté › "; else -> "Carte SD › " }
    return (where + p).trimEnd(' ', '›').ifEmpty { "Stockage interne" }
}

data class ScanReport(
    val seconds: Double,
    val total: Int,
    val added: List<Track>,
    val removed: List<Track>,
    val moved: List<Track>,
    val duplicates: Int,
)
