package ma.bendi.music.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Tout ce qui reste dans l'application : corrections, masqués, reprises, réglages. Rien n'est écrit dans les fichiers audio. */
class Store(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("bendi", Context.MODE_PRIVATE)
    private val cache = File(ctx.filesDir, "library.json")

    fun loadLibrary(): List<Track>? = runCatching { if (cache.exists()) Track.listFromJson(cache.readText()) else null }.getOrNull()
    fun saveLibrary(l: List<Track>) { runCatching { val tmp = File(cache.path + ".tmp"); tmp.writeText(Track.listToJson(l)); tmp.renameTo(cache) } }

    private fun obj(k: String) = runCatching { JSONObject(p.getString(k, "{}")!!) }.getOrDefault(JSONObject())
    private fun arr(k: String) = runCatching { JSONArray(p.getString(k, "[]")!!) }.getOrDefault(JSONArray())

    var corrections: Map<String, Pair<String?, String?>>
        get() { val o = obj("corr"); return o.keys().asSequence().associateWith { val c = o.getJSONObject(it); (c.optString("t").ifEmpty { null }) to (c.optString("a").ifEmpty { null }) } }
        set(v) { val o = JSONObject(); v.forEach { (k, c) -> o.put(k, JSONObject().put("t", c.first ?: "").put("a", c.second ?: "")) }; p.edit().putString("corr", o.toString()).apply() }

    private fun strSet(k: String): Set<String> { val a = arr(k); return (0 until a.length()).map { a.getString(it) }.toSet() }
    private fun putSet(k: String, s: Collection<String>) { p.edit().putString(k, JSONArray(s.toList()).toString()).apply() }

    var hidden: Set<String> get() = strSet("hidden"); set(v) = putSet("hidden", v)
    var hiddenFolders: Set<String> get() = strSet("hiddenF"); set(v) = putSet("hiddenF", v)
    /** Dossiers exclus à la main (avec leurs sous-dossiers). */
    var excludedFolders: Set<String> get() = strSet("exclF"); set(v) = putSet("exclF", v)
    /** Dossiers exclus automatiquement que l'utilisateur veut quand même voir. */
    var allowedFolders: Set<String> get() = strSet("allowF"); set(v) = putSet("allowF", v)
    var extraFolders: Set<String> get() = strSet("extraF"); set(v) = putSet("extraF", v)

    /** Décisions « À vérifier » : clé -> "add" ou "hide". */
    var review: Map<String, String>
        get() { val o = obj("review"); return o.keys().asSequence().associateWith { o.getString(it) } }
        set(v) { p.edit().putString("review", JSONObject(v as Map<*, *>).toString()).apply() }

    var resume: Map<String, Long>
        get() { val o = obj("resume"); return o.keys().asSequence().associateWith { o.getLong(it) } }
        set(v) { p.edit().putString("resume", JSONObject(v as Map<*, *>).toString()).apply() }

    var recent: List<String>
        get() { val a = arr("recent"); return (0 until a.length()).map { a.getString(it) } }
        set(v) { p.edit().putString("recent", JSONArray(v.take(20)).toString()).apply() }

    var theme: String get() = p.getString("theme", "system")!!; set(v) = p.edit().putString("theme", v).apply()
    var view: String get() = p.getString("view", "folders")!!; set(v) = p.edit().putString("view", v).apply()
    var autoWeekly: Boolean get() = p.getBoolean("auto", true); set(v) = p.edit().putBoolean("auto", v).apply()
    var lastScan: Long get() = p.getLong("lastScan", 0); set(v) = p.edit().putLong("lastScan", v).apply()
    var lastScanSeconds: Float get() = p.getFloat("lastScanS", 0f); set(v) = p.edit().putFloat("lastScanS", v).apply()
    var generation: String get() = p.getString("gen", "")!!; set(v) = p.edit().putString("gen", v).apply()
    var durDesc: Boolean get() = p.getBoolean("durDesc", false); set(v) = p.edit().putBoolean("durDesc", v).apply()

    /** Dernière file de lecture, pour la retrouver après un redémarrage. */
    var lastQueue: List<String>
        get() { val a = arr("lastQ"); return (0 until a.length()).map { a.getString(it) } }
        set(v) { p.edit().putString("lastQ", JSONArray(v).toString()).apply() }
    var lastIndex: Int get() = p.getInt("lastI", 0); set(v) = p.edit().putInt("lastI", v).apply()
    var lastSource: String get() = p.getString("lastSrc", "")!!; set(v) = p.edit().putString("lastSrc", v).apply()

    /** Mini-lecteur fermé par l'utilisateur : on ne recharge pas la file au prochain démarrage. */
    var miniClosed: Boolean get() = p.getBoolean("miniX", false); set(v) = p.edit().putBoolean("miniX", v).apply()
    /** Dernière écoute arrêtée en fermant le mini-lecteur, pour la reprendre depuis l'accueil. */
    var lastStopKey: String get() = p.getString("stopK", "")!!; set(v) = p.edit().putString("stopK", v).apply()
    var lastStopPos: Long get() = p.getLong("stopP", 0L); set(v) = p.edit().putLong("stopP", v).apply()
}
