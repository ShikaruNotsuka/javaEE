package uy.cargauy.mobile.data.auth

import com.google.gson.Gson
import kotlinx.coroutines.flow.StateFlow
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.remote.AuthApi
import uy.cargauy.mobile.data.remote.AuthResponseDto
import uy.cargauy.mobile.data.remote.FakeAuthApi
import uy.cargauy.mobile.data.remote.GubUyExchangeRequestDto
import uy.cargauy.mobile.data.remote.LoginRequestDto
import uy.cargauy.mobile.sync.SyncStatusStore
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

sealed interface LoginResult {
    data class Success(val email: String) : LoginResult
    data class Error(val message: String) : LoginResult
}

/**
 * Repositorio de autenticación del chofer (M2 + G4).
 * Conecta la pantalla de Login con `POST /api/auth/login` y el flujo OIDC de `gub.uy`
 * (`GET /api/auth/gubuy/login?client=app` -> deep link `cargauy://login?...`),
 * persistiendo el token cifrado en [TokenStore].
 * El `client_secret` de gub.uy nunca se incluye en la app.
 */
class AuthRepository(
    private val authApi: AuthApi,
    private val tokenStore: TokenStore,
    private val syncStatusStore: SyncStatusStore? = null,
    val accessState: AccessState = AccessState(),
    private val allowOfflineDemoFallback: Boolean = false
) {
    private val gson = Gson()
    private val fallbackDemoApi = FakeAuthApi()

    val isAuthenticated: StateFlow<Boolean> = tokenStore.isAuthenticated

    fun currentUserEmail(): String? = tokenStore.getUserEmail()

    /**
     * Revalida el acceso con `GET /auth/me` (M16): al abrir la app y antes de sincronizar.
     * Si el token ya no sirve lo borra (los eventos pendientes quedan guardados); si ya no es
     * chofer o no tiene empresa, mantiene la sesión y lo deja anotado en [accessState].
     */
    suspend fun revalidateAccess(): AccessCheck {
        val token = tokenStore.getToken()
        if (token.isNullOrBlank()) return AccessCheck.SessionExpired
        if (allowOfflineDemoFallback && token.startsWith(FakeAuthApi.DEMO_TOKEN_PREFIX)) return AccessCheck.Granted
        val response = try {
            authApi.me()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return AccessCheck.Unknown
        } catch (e: RuntimeException) {
            return AccessCheck.Unknown
        }
        val body = response.body()
        val check = when {
            response.isSuccessful && body != null -> AccessRules.fromUser(body)
            response.code() == 401 -> AccessRules.fromUnauthorized(
                AccessRules.errorCode(runCatching { response.errorBody()?.string() }.getOrNull())
            )
            else -> AccessCheck.Unknown
        }
        accessState.record(check)
        if (check.endsSession) tokenStore.clear()
        return check
    }

    /**
     * El servidor cortó la sesión (401 al pedir el viaje o al sincronizar): vuelve al login
     * con el motivo, sin tocar los eventos pendientes.
     */
    fun endSessionByServer() {
        if (accessState.loginNotice.value == null) accessState.record(AccessCheck.SessionExpired)
        tokenStore.clear()
        syncStatusStore?.set(SyncStatus.OK)
    }

    /** Cuándo vence la sesión actual (campo `exp` del token), o null si no se puede saber. */
    fun sessionExpiresAt(): Instant? = SessionExpiry.expiresAt(tokenStore.getToken())

    /**
     * Construye la URL de inicio de login con Usuario gub.uy en el navegador del sistema.
     * En el emulador se reemplaza `10.0.2.2` por `localhost` para usar junto con
     * `adb reverse tcp:8080 tcp:8080`, ya que ID Uruguay solo redirige a `http://localhost:8080`.
     */
    fun gubUyLoginUrl(apiBaseUrl: String): String {
        val base = apiBaseUrl.trim().trimEnd('/')
            .replace("://10.0.2.2", "://localhost")
        return "$base/auth/gubuy/login?client=app"
    }

    suspend fun login(email: String, password: String): LoginResult {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return LoginResult.Error("Ingresá un correo electrónico válido.")
        }
        if (password.isBlank()) {
            return LoginResult.Error("Ingresá tu contraseña.")
        }

        // La respuesta del servidor reemplaza el aviso anterior (evita mostrar el mismo mensaje dos veces).
        accessState.reset()
        val request = LoginRequestDto(email = cleanEmail, password = password)
        val response = try {
            authApi.login(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (allowOfflineDemoFallback) {
                fallbackDemoApi.login(request)
            } else {
                return LoginResult.Error("No se pudo conectar con el servidor. Verificá tu conexión o el contenedor WildFly.")
            }
        } catch (e: RuntimeException) {
            return LoginResult.Error("Respuesta inválida del servidor al iniciar sesión.")
        }

        if (response.isSuccessful) {
            val body = response.body()
            val token = body?.token?.takeIf { it.isNotBlank() }
                ?: return LoginResult.Error("El servidor no devolvió un token válido.")

            val roles = body.user?.roles.orEmpty()
            if (roles.isNotEmpty() && DRIVER_ROLE !in roles) {
                return LoginResult.Error(MISSING_DRIVER_ROLE_MESSAGE)
            }

            val resolvedEmail = body.user?.email ?: cleanEmail
            tokenStore.saveSession(token = token, email = resolvedEmail)
            syncStatusStore?.set(SyncStatus.OK)
            accessState.reset()
            return LoginResult.Success(resolvedEmail)
        }

        val errorBody = response.errorBody()?.string()
        val parsedMessage = try {
            errorBody?.let { gson.fromJson(it, AuthResponseDto::class.java)?.message }
        } catch (_: Exception) {
            null
        }

        val message = when {
            !parsedMessage.isNullOrBlank() -> parsedMessage
            response.code() == 401 -> "Correo o contraseña incorrectos."
            response.code() == 400 -> "Datos de acceso inválidos."
            else -> "Error al iniciar sesión (HTTP ${response.code()})."
        }
        return LoginResult.Error(message)
    }

    /**
     * Procesa el deep link `cargauy://login?...` recibido tras autenticarse con Usuario gub.uy (G4, CU-01).
     * El servidor no manda el token en la URL: manda un código de un solo uso (`code`) que se canjea
     * en `POST /auth/gubuy/exchange`. Verifica que el usuario tenga el rol `DRIVER` y guarda el token.
     */
    suspend fun loginWithGubUyCallback(callbackUri: String): LoginResult {
        val params = parseCallbackParams(callbackUri)
        val errorCode = params["error"]?.takeIf { it.isNotBlank() }
        val errorMessage = params["message"]?.takeIf { it.isNotBlank() }
            ?: params["error_description"]?.takeIf { it.isNotBlank() }
        val code = params["code"]?.trim()?.takeIf { it.isNotBlank() }

        if (errorCode != null || (code == null && errorMessage != null)) {
            return LoginResult.Error(
                errorMessage ?: "No se pudo iniciar sesión con Keycloak ($errorCode)."
            )
        }
        if (code == null) {
            return LoginResult.Error("El servidor no devolvió un código de ingreso válido.")
        }

        accessState.reset()
        val response = try {
            authApi.exchangeGubUyCode(GubUyExchangeRequestDto(code))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return LoginResult.Error("No se pudo conectar con el servidor. Verificá tu conexión o el contenedor WildFly.")
        } catch (e: RuntimeException) {
            return LoginResult.Error("Respuesta inválida del servidor al ingresar con Keycloak.")
        }

        if (!response.isSuccessful) {
            val parsedMessage = try {
                response.errorBody()?.string()?.let { gson.fromJson(it, AuthResponseDto::class.java)?.message }
            } catch (_: Exception) {
                null
            }
            return LoginResult.Error(
                parsedMessage?.takeIf { it.isNotBlank() }
                    ?: "No se pudo ingresar con Keycloak (HTTP ${response.code()})."
            )
        }

        val body = response.body()
        val token = body?.token?.takeIf { it.isNotBlank() }
            ?: return LoginResult.Error("El servidor no devolvió un token válido.")
        if (DRIVER_ROLE !in body.user?.roles.orEmpty()) {
            return LoginResult.Error(MISSING_DRIVER_ROLE_MESSAGE)
        }

        val finalEmail = body.user?.email?.takeIf { it.isNotBlank() } ?: "chofer@gub.uy"
        tokenStore.saveSession(token = token, email = finalEmail)
        syncStatusStore?.set(SyncStatus.OK)
        accessState.reset()
        return LoginResult.Success(finalEmail)
    }

    /** Cierre de sesión a mano. */
    fun logout() {
        tokenStore.clear()
        syncStatusStore?.set(SyncStatus.OK)
        accessState.reset()
    }

    private fun parseCallbackParams(callbackUri: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val uri = try {
            URI(callbackUri.trim())
        } catch (_: Exception) {
            null
        }

        val rawQuery = uri?.rawQuery ?: callbackUri.substringAfter('?', "").substringBefore('#')
        val rawFragment = uri?.rawFragment ?: callbackUri.substringAfter('#', "")

        for (section in listOf(rawQuery, rawFragment)) {
            if (section.isBlank()) continue
            for (pair in section.split('&')) {
                if (pair.isBlank()) continue
                val idx = pair.indexOf('=')
                val key = if (idx >= 0) pair.substring(0, idx) else pair
                val value = if (idx >= 0) pair.substring(idx + 1) else ""
                val decodedKey = urlDecode(key)
                if (decodedKey.isNotBlank() && decodedKey !in result) {
                    result[decodedKey] = urlDecode(value)
                }
            }
        }
        return result
    }

    private fun urlDecode(value: String): String = try {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    } catch (_: Exception) {
        value
    }

    companion object {
        const val DRIVER_ROLE = "DRIVER"
        const val MISSING_DRIVER_ROLE_MESSAGE = "Tu usuario no tiene el rol de Chofer (DRIVER)."
    }
}
