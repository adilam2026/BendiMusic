package ma.bendi.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Repo
import ma.bendi.music.data.Track
import ma.bendi.music.ui.MainActivity

/**
 * Lecture en arrière-plan avec Media3 : notification, écran verrouillé, commandes Bluetooth,
 * pause quand le casque se déconnecte, gestion du focus audio (appels, autres applis).
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastSaved = 0L

    private val saver = object : Runnable {
        override fun run() {
            session?.player?.let { saveResume(it) }
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val key = mediaItem?.mediaId ?: return
                val s = Repo.store
                s.recent = (listOf(key) + s.recent.filter { it != key }).take(30)
                s.lastIndex = player.currentMediaItemIndex
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { saveResume(player) }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) { player.currentMediaItem?.mediaId?.let { clearResume(it) } }
            }
            override fun onPlayerError(error: PlaybackException) {
                // Fichier déplacé ou supprimé : on passe au suivant au lieu de s'arrêter.
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem(); player.prepare(); player.play()
                }
            }
        })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
        restoreQueue(player)
        handler.postDelayed(saver, 5000)
    }

    private fun restoreQueue(player: ExoPlayer) {
        val s = Repo.store; val lib = Repo.lib.value
        if (s.miniClosed) return // fermé par l'utilisateur : rien ne se réaffiche tant qu'aucun morceau n'est relancé
        val items = s.lastQueue.mapNotNull { lib.byKey[it] }.map { item(it, lib) }
        if (items.isEmpty()) return
        val idx = s.lastIndex.coerceIn(0, items.size - 1)
        val pos = s.resume[items[idx].mediaId] ?: 0L
        player.setMediaItems(items, idx, pos)
        player.prepare()
    }

    private fun saveResume(p: Player) {
        val key = p.currentMediaItem?.mediaId ?: return
        val dur = p.duration; val pos = p.currentPosition
        if (dur == C.TIME_UNSET || dur < LONG_MS) return
        val s = Repo.store
        if (pos > 30_000 && pos < dur - 30_000) {
            if (kotlin.math.abs(pos - lastSaved) < 2000) return
            lastSaved = pos
            s.resume = s.resume + (key to pos)
        } else if (pos >= dur - 30_000) clearResume(key)
    }

    private fun clearResume(key: String) { val s = Repo.store; if (key in s.resume) s.resume = s.resume - key }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(saver)
        session?.run { saveResume(player); player.release(); release() }
        session = null
        super.onDestroy()
    }

    companion object {
        const val LONG_MS = 20 * 60 * 1000L

        fun item(t: Track, lib: Lib): MediaItem {
            val i = lib.info(t)
            val md = MediaMetadata.Builder()
                .setTitle(i.title)
                .setArtist(i.artist ?: "Artiste inconnu")
                .setDisplayTitle(i.title)
                .setIsPlayable(true).setIsBrowsable(false)
            t.albumId?.let { md.setArtworkUri(Uri.parse("content://media/external/audio/albumart/$it")) }
            return MediaItem.Builder().setMediaId(t.key).setUri(t.uri).setMediaMetadata(md.build()).build()
        }
    }
}
