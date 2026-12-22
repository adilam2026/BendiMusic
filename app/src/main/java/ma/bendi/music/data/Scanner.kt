package ma.bendi.music.data

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile

/**
 * Lecture de l'index MediaStore d'Android : une seule requête par volume (stockage interne, carte SD).
 * C'est ce qui rend l'analyse rapide : Android a déjà indexé les fichiers, on ne parcourt pas le disque.
 */
object Scanner {

    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "amr", "mka", "3gp")

    fun scan(ctx: Context, previous: List<Track>, extraFolders: Set<String>): List<Track> {
        val out = ArrayList<Track>(2048)
        val volumes = runCatching { MediaStore.getExternalVolumeNames(ctx) }.getOrDefault(setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY))
        for (vol in volumes) out += queryVolume(ctx, vol)
        fixDurations(ctx, out, previous)
        if (extraFolders.isNotEmpty()) {
            val prevByUri = previous.filter { it.fromFolder }.associateBy { it.uri }
            val seen = out.mapTo(HashSet()) { it.fileName.lowercase() + "|" + it.size }
            for (tree in extraFolders) out += scanTree(ctx, Uri.parse(tree), prevByUri, seen)
        }
        return out
    }

    fun generation(ctx: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ""
        val volumes = runCatching { MediaStore.getExternalVolumeNames(ctx) }.getOrDefault(emptySet())
        // Ce numéro force une nouvelle analyse après une mise à jour qui change les règles (v3 : exclusions affinées).
        return "v3|" + volumes.sorted().joinToString(";") { "$it:" + runCatching { MediaStore.getGeneration(ctx, it) }.getOrDefault(0L) }
    }

    private fun queryVolume(ctx: Context, vol: String): List<Track> {
        val base = MediaStore.Audio.Media.getContentUri(vol)
        val cols = mutableListOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.IS_MUSIC, MediaStore.Audio.Media.IS_RINGTONE, MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.IS_NOTIFICATION, MediaStore.Audio.Media.IS_PODCAST, MediaStore.Audio.Media.IS_AUDIOBOOK,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) cols += MediaStore.Audio.Media.IS_RECORDING
        val res = ArrayList<Track>()
        val c: Cursor = ctx.contentResolver.query(base, cols.toTypedArray(), null, null, null) ?: return res
        c.use {
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iPath = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
            val iAlb = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val iMod = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val iMusic = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC)
            val iRing = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_RINGTONE)
            val iAlarm = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_ALARM)
            val iNotif = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_NOTIFICATION)
            val iPod = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_PODCAST)
            val iBook = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_AUDIOBOOK)
            val iRec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) c.getColumnIndex(MediaStore.Audio.Media.IS_RECORDING) else -1
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val name = c.getString(iName) ?: continue
                val rel = c.getString(iPath) ?: ""
                val flags = Rules.Flags(
                    ringtone = c.getInt(iRing) == 1, alarm = c.getInt(iAlarm) == 1, notification = c.getInt(iNotif) == 1,
                    podcast = c.getInt(iPod) == 1, audiobook = c.getInt(iBook) == 1, recording = iRec >= 0 && c.getInt(iRec) == 1,
                )
                val rawTitle = c.getString(iTitle)
                val noExt = name.substringBeforeLast('.')
                val tagTitle = rawTitle?.takeIf { Rules.validTag(it) && it != noExt && it != name }
                val dur = if (c.isNull(iDur)) null else c.getLong(iDur).takeIf { it > 0 }
                res += Track(
                    key = "ms:$vol:$id",
                    uri = ContentUris.withAppendedId(base, id).toString(),
                    volume = vol, relPath = rel, fileName = name,
                    tagTitle = tagTitle, tagArtist = c.getString(iArtist)?.takeIf { Rules.validTag(it) },
                    durationMs = dur, albumId = if (c.isNull(iAlb)) null else c.getLong(iAlb),
                    size = c.getLong(iSize), modified = c.getLong(iMod),
                    isMusic = c.getInt(iMusic) == 1, excl = Rules.exclusionFor(rel, flags, name, tagTitle, c.getString(iArtist)),
                )
            }
        }
        return res
    }

    /**
     * Certains fichiers (souvent des enregistrements) sont indexés par Android sans durée, ou avec une durée
     * de moins d'une seconde qui est fausse. On relit alors la durée dans le fichier lui-même, une seule fois :
     * le résultat est gardé tant que le fichier ne change pas. Le temps passé est plafonné pour tenir les 15 s ;
     * ce qui n'a pas pu être relu reste en « Durée inconnue » (jamais caché) et sera relu à l'analyse suivante.
     */
    private fun fixDurations(ctx: Context, list: ArrayList<Track>, previous: List<Track>) {
        val prev = previous.associateBy { it.key }
        val deadline = System.nanoTime() + 6_000_000_000L
        for (i in list.indices) {
            val t = list[i]
            if (t.excl != null || !Rules.suspectDuration(t.durationMs)) continue
            val old = prev[t.key]
            if (old != null && old.durChecked && old.size == t.size && old.modified == t.modified) {
                list[i] = t.copy(durationMs = old.durationMs, durChecked = true); continue
            }
            if (System.nanoTime() > deadline) { list[i] = t.copy(durationMs = null); continue }
            val real = runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(ctx, Uri.parse(t.uri))
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                } finally { runCatching { r.release() } }
            }.getOrNull()?.takeIf { it > 0 }
            list[i] = t.copy(durationMs = real, durChecked = real != null)
        }
    }

    /** Dossier ajouté à la main (sélecteur Android) : utile pour les fichiers qu'Android n'a pas indexés. */
    private fun scanTree(ctx: Context, tree: Uri, prev: Map<String, Track>, seen: MutableSet<String>): List<Track> {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return emptyList()
        if (!root.canRead()) return emptyList()
        val res = ArrayList<Track>()
        val rootName = root.name ?: "Dossier ajouté"
        fun walk(dir: DocumentFile, path: String, depth: Int) {
            if (depth > 8) return
            for (f in dir.listFiles()) {
                val n = f.name ?: continue
                if (f.isDirectory) { walk(f, "$path$n/", depth + 1); continue }
                val ext = n.substringAfterLast('.', "").lowercase()
                if (ext !in AUDIO_EXT && f.type?.startsWith("audio/") != true) continue
                val rel = path
                val size = f.length(); val mod = f.lastModified() / 1000
                if (!seen.add(n.lowercase() + "|" + size)) continue // déjà indexé par Android
                val uri = f.uri.toString()
                val old = prev[uri]
                if (old != null && old.size == size && old.modified == mod) { res += old.copy(relPath = rel, excl = Rules.exclusionFor(rel, Rules.Flags(), n, old.tagTitle, old.tagArtist)); continue }
                var title: String? = null; var artist: String? = null; var dur: Long? = null
                runCatching {
                    MediaMetadataRetriever().apply {
                        setDataSource(ctx, f.uri)
                        title = extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        artist = extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        dur = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        release()
                    }
                }
                res += Track(
                    key = "doc:$uri", uri = uri, volume = "folder", relPath = rel, fileName = n,
                    tagTitle = title?.takeIf { Rules.validTag(it) }, tagArtist = artist?.takeIf { Rules.validTag(it) },
                    durationMs = dur?.takeIf { it > 0 }, albumId = null, size = size, modified = mod,
                    isMusic = true, excl = Rules.exclusionFor(rel, Rules.Flags(), n, title, artist), fromFolder = true, durChecked = true,
                )
            }
        }
        walk(root, "$rootName/", 0)
        return res
    }

    fun report(old: List<Track>, new: List<Track>, seconds: Double, visible: Int, shown: (Track) -> Boolean): ScanReport {
        val oldBy = old.associateBy { it.key }; val newBy = new.associateBy { it.key }
        val considered = { t: Track -> shown(t) && !Rules.tooShort(t.durationMs, t.durChecked) }
        val added = new.filter { considered(it) && it.key !in oldBy }
        val removedRaw = old.filter { considered(it) && it.key !in newBy }
        // Un fichier déplacé garde souvent son identifiant ; sinon on le reconnaît par nom + taille.
        val movedSame = new.filter { considered(it) && oldBy[it.key]?.let { o -> o.relPath != it.relPath } == true }
        val sig = { t: Track -> t.fileName.lowercase() + "|" + t.size }
        val addedSig = added.groupBy(sig)
        val movedOther = removedRaw.mapNotNull { r -> addedSig[sig(r)]?.firstOrNull() }
        val movedKeys = movedOther.map { it.key }.toSet()
        val removed = removedRaw.filter { addedSig[sig(it)] == null }
        val dups = new.filter(considered).groupBy(sig).values.count { it.size > 1 }
        return ScanReport(seconds, visible, added.filter { it.key !in movedKeys }, removed, movedSame + movedOther, dups)
    }
}
