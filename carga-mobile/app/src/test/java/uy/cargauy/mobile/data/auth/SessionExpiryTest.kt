package uy.cargauy.mobile.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Base64

class SessionExpiryTest {

    private val now = Instant.parse("2026-10-23T12:00:00Z")

    private fun jwt(payloadJson: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = encoder.encodeToString(payloadJson.toByteArray())
        return "$header.$payload.firma"
    }

    @Test
    fun `lee el vencimiento exp del token`() {
        val token = jwt("""{"sub":"7","roles":["DRIVER"],"exp":1792760400}""")
        assertEquals(Instant.ofEpochSecond(1792760400), SessionExpiry.expiresAt(token))
    }

    @Test
    fun `sin exp o con un token que no es JWT no hay vencimiento`() {
        assertNull(SessionExpiry.expiresAt(jwt("""{"sub":"7"}""")))
        assertNull(SessionExpiry.expiresAt("demo-local-only"))
        assertNull(SessionExpiry.expiresAt("a.@@no-es-base64@@.c"))
        assertNull(SessionExpiry.expiresAt(null))
    }

    @Test
    fun `no avisa si queda mas tiempo que el umbral`() {
        assertNull(SessionExpiry.warning(now.plus(Duration.ofHours(10)), now))
        assertNull(SessionExpiry.warning(null, now))
    }

    @Test
    fun `avisa cuando quedan menos de 3 horas`() {
        val warning = SessionExpiry.warning(now.plus(Duration.ofMinutes(135)), now)
        assertEquals(SessionExpiry.Warning.ExpiresSoon(Duration.ofMinutes(135)), warning)
    }

    @Test
    fun `avisa que vencio si ya paso la hora`() {
        assertEquals(SessionExpiry.Warning.Expired, SessionExpiry.warning(now.minusSeconds(1), now))
        assertEquals(SessionExpiry.Warning.Expired, SessionExpiry.warning(now, now))
    }

    @Test
    fun `formatea el tiempo restante`() {
        assertEquals("2 h 15 min", SessionExpiry.format(Duration.ofMinutes(135)))
        assertEquals("3 h", SessionExpiry.format(Duration.ofHours(3)))
        assertEquals("45 min", SessionExpiry.format(Duration.ofMinutes(45)))
        assertEquals("menos de 1 min", SessionExpiry.format(Duration.ofSeconds(30)))
    }
}
