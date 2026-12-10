package uy.cargauy.mobile.data.auth

import com.google.gson.JsonParser
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Vencimiento de la sesión (M14). El token JWT no está cifrado: su contenido (`exp`) se puede
 * leer sin la clave del servidor, así la app avisa antes de que venza aunque no haya conexión.
 * Solo se usa para avisar; la validez real del token la decide siempre el servidor.
 */
object SessionExpiry {

    /** Con menos de este tiempo de sesión, se avisa al chofer. El token dura 12 h (docs/auth.md). */
    val WARNING_THRESHOLD: Duration = Duration.ofHours(3)

    sealed interface Warning {
        data class ExpiresSoon(val remaining: Duration) : Warning
        data object Expired : Warning
    }

    /** Fecha de vencimiento (`exp`) del token, o null si no es un JWT legible. */
    fun expiresAt(token: String?): Instant? {
        val payload = token?.split('.')?.takeIf { it.size == 3 }?.get(1) ?: return null
        return try {
            val json = String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
            val exp = JsonParser.parseString(json).asJsonObject.get("exp") ?: return null
            Instant.ofEpochSecond(exp.asLong)
        } catch (_: RuntimeException) {
            null
        }
    }

    /** Aviso a mostrar, o null si la sesión todavía tiene tiempo de sobra (o no se conoce el vencimiento). */
    fun warning(expiresAt: Instant?, now: Instant, threshold: Duration = WARNING_THRESHOLD): Warning? {
        if (expiresAt == null) return null
        val remaining = Duration.between(now, expiresAt)
        return when {
            remaining.isNegative || remaining.isZero -> Warning.Expired
            remaining <= threshold -> Warning.ExpiresSoon(remaining)
            else -> null
        }
    }

    /** "2 h 15 min", "45 min" o "menos de 1 min". */
    fun format(remaining: Duration): String {
        val hours = remaining.toHours()
        val minutes = remaining.toMinutes() % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours h $minutes min"
            hours > 0 -> "$hours h"
            minutes > 0 -> "$minutes min"
            else -> "menos de 1 min"
        }
    }
}
