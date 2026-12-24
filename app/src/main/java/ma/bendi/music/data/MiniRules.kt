package ma.bendi.music.data

import kotlin.math.abs

/** Règles pures du mini-lecteur (sans Android), testées à part. */
object MiniRules {
    /** Part de la largeur à dépasser pour fermer le mini-lecteur d'un balayage. */
    const val SWIPE_SHARE = 0.35f
    /** Vitesse (px/s) d'un balayage rapide qui ferme même sur une courte distance. */
    const val FLING_SPEED = 1500f
    /** Près du début ou de la fin, on ne garde pas de position : on repartira du début. */
    const val EDGE_MS = 5_000L

    /** Le mini-lecteur ne s'affiche que s'il y a un morceau et que l'utilisateur ne l'a pas fermé. */
    fun visible(curKey: String?, closed: Boolean): Boolean = curKey != null && !closed

    /** Vrai si le balayage horizontal doit fermer le mini-lecteur. */
    fun dismissed(offsetPx: Float, widthPx: Float, velocityPx: Float = 0f): Boolean {
        if (widthPx <= 0f) return false
        val d = abs(offsetPx)
        return d > widthPx * SWIPE_SHARE || (abs(velocityPx) > FLING_SPEED && d > widthPx * 0.1f)
    }

    /** Position gardée quand on ferme le mini-lecteur. */
    fun posToKeep(posMs: Long, durMs: Long): Long =
        if (posMs < EDGE_MS || (durMs > 0 && posMs > durMs - EDGE_MS)) 0L else posMs

    /** Où reprendre un morceau : la reprise des morceaux longs d'abord, sinon la dernière écoute fermée. */
    fun resumeAt(key: String, resume: Map<String, Long>, lastStopKey: String?, lastStopPos: Long): Long =
        resume[key] ?: if (key == lastStopKey) lastStopPos else 0L
}
