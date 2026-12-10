package uy.cargauy.mobile.data.auth

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import uy.cargauy.mobile.data.remote.AuthApi
import uy.cargauy.mobile.data.remote.AuthInterceptor
import uy.cargauy.mobile.data.remote.AuthResponseDto
import uy.cargauy.mobile.data.remote.AuthenticatedUserDto
import uy.cargauy.mobile.data.remote.FakeAuthApi
import uy.cargauy.mobile.data.remote.GubUyExchangeRequestDto
import uy.cargauy.mobile.data.remote.LoginRequestDto
import java.util.Base64

class AuthRepositoryTest {

    private fun jwt(payloadJson: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = encoder.encodeToString(payloadJson.toByteArray())
        return "$header.$payload.firma"
    }

    @Test
    fun `login exitoso guarda el token y marca la sesion como autenticada`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(FakeAuthApi(), tokenStore)

        val result = repo.login("chofer@demo.uy", "123456")

        assertTrue(result is LoginResult.Success)
        assertTrue(repo.isAuthenticated.value)
        assertFalse(tokenStore.getToken().isNullOrBlank())
        assertEquals("chofer@demo.uy", repo.currentUserEmail())
    }

    @Test
    fun `login con credenciales invalidas devuelve error y no guarda token`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(FakeAuthApi(), tokenStore)

        val result = repo.login("chofer@demo.uy", "wrong")

        assertTrue(result is LoginResult.Error)
        assertFalse(repo.isAuthenticated.value)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `login rechaza usuario sin rol DRIVER`() = runBlocking {
        val nonDriverApi = object : AuthApi {
            override suspend fun login(request: LoginRequestDto): Response<AuthResponseDto> =
                Response.success(
                    AuthResponseDto(
                        authenticated = true,
                        message = "OK",
                        error = null,
                        token = "token-empresa",
                        tokenType = "Bearer",
                        expiresIn = 43200L,
                        user = AuthenticatedUserDto(
                            id = 2L,
                            email = request.email,
                            nationalId = "11111111",
                            active = true,
                            roles = listOf("RESPONSIBLE"),
                            companyId = 1L
                        )
                    )
                )

            override suspend fun me(): Response<AuthenticatedUserDto> =
                throw UnsupportedOperationException()

            override suspend fun exchangeGubUyCode(request: GubUyExchangeRequestDto): Response<AuthResponseDto> =
                throw UnsupportedOperationException()
        }

        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(nonDriverApi, tokenStore)

        val result = repo.login("empresa@demo.uy", "123456")

        assertTrue(result is LoginResult.Error)
        assertEquals(AuthRepository.MISSING_DRIVER_ROLE_MESSAGE, (result as LoginResult.Error).message)
        assertFalse(repo.isAuthenticated.value)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `gubUyLoginUrl arma el endpoint client app sobre localhost para adb reverse`() {
        val repo = AuthRepository(FakeAuthApi(), InMemoryTokenStore())

        assertEquals(
            "http://localhost:8080/carga-uy/api/auth/gubuy/login?client=app",
            repo.gubUyLoginUrl("http://10.0.2.2:8080/carga-uy/api/")
        )
    }

    /** Servidor simulado que canjea un único código por la respuesta indicada. */
    private class ExchangeApi(private val validCode: String, private val user: AuthenticatedUserDto) : AuthApi {
        val received = mutableListOf<String>()

        override suspend fun login(request: LoginRequestDto): Response<AuthResponseDto> =
            throw UnsupportedOperationException()

        override suspend fun me(): Response<AuthenticatedUserDto> =
            throw UnsupportedOperationException()

        override suspend fun exchangeGubUyCode(request: GubUyExchangeRequestDto): Response<AuthResponseDto> {
            received += request.code
            if (request.code != validCode) {
                return Response.error(
                    401,
                    """{"authenticated":false,"error":"INVALID_CREDENTIALS","message":"El código de ingreso no es válido o venció."}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
            return Response.success(
                AuthResponseDto(true, "Login correcto.", null, "jwt-de-gubuy", "Bearer", 43200L, user)
            )
        }
    }

    private fun gubUyUser(roles: List<String>) = AuthenticatedUserDto(
        id = 7L, email = "chofer.gubuy@demo.uy", nationalId = "45678901",
        active = true, roles = roles, companyId = if ("DRIVER" in roles) 3L else null
    )

    @Test
    fun `callback de gub uy canjea el codigo y autentica al chofer`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val api = ExchangeApi("codigo-1", gubUyUser(listOf("DRIVER")))
        val repo = AuthRepository(api, tokenStore)

        val result = repo.loginWithGubUyCallback("cargauy://login?code=codigo-1")

        assertEquals(LoginResult.Success("chofer.gubuy@demo.uy"), result)
        assertEquals(listOf("codigo-1"), api.received)
        assertEquals("jwt-de-gubuy", tokenStore.getToken())
        assertTrue(repo.isAuthenticated.value)
    }

    @Test
    fun `callback de gub uy sin rol DRIVER muestra el mismo mensaje y no guarda token`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(ExchangeApi("codigo-1", gubUyUser(emptyList())), tokenStore)

        val result = repo.loginWithGubUyCallback("cargauy://login?code=codigo-1")

        assertEquals(LoginResult.Error(AuthRepository.MISSING_DRIVER_ROLE_MESSAGE), result)
        assertFalse(repo.isAuthenticated.value)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `callback de gub uy con codigo vencido muestra el mensaje del servidor`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(ExchangeApi("codigo-1", gubUyUser(listOf("DRIVER"))), tokenStore)

        val result = repo.loginWithGubUyCallback("cargauy://login?code=otro")

        assertEquals(LoginResult.Error("El código de ingreso no es válido o venció."), result)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `callback de gub uy ya no acepta un token en la URL`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val api = ExchangeApi("codigo-1", gubUyUser(listOf("DRIVER")))
        val repo = AuthRepository(api, tokenStore)
        val token = jwt("""{"sub":"7","email":"chofer.gubuy@demo.uy","roles":["DRIVER"],"exp":1792760400}""")

        val result = repo.loginWithGubUyCallback("cargauy://login?token=$token")

        assertTrue(result is LoginResult.Error)
        assertTrue(api.received.isEmpty())
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `callback de gub uy con error devuelve mensaje y no autentica`() = runBlocking {
        val tokenStore = InMemoryTokenStore()
        val repo = AuthRepository(FakeAuthApi(), tokenStore)

        val result = repo.loginWithGubUyCallback("cargauy://login?error=access_denied&message=Acceso+cancelado")

        assertEquals(LoginResult.Error("Acceso cancelado"), result)
        assertFalse(repo.isAuthenticated.value)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `logout borra el token y desactiva la sesion`() = runBlocking {
        val tokenStore = InMemoryTokenStore("jwt-inicial")
        val repo = AuthRepository(FakeAuthApi(), tokenStore)
        assertTrue(repo.isAuthenticated.value)

        repo.logout()

        assertFalse(repo.isAuthenticated.value)
        assertNull(tokenStore.getToken())
    }

    @Test
    fun `AuthInterceptor agrega Authorization Bearer y limpia el token si recibe 401`() {
        val tokenStore = InMemoryTokenStore("mi-jwt-secreto")
        val interceptor = AuthInterceptor(tokenStore)
        var capturedAuthHeader: String? = null

        val chain = FakeInterceptorChain(
            request = Request.Builder()
                .url("http://10.0.2.2:8080/carga-uy/api/chofer/viaje-asignado")
                .build(),
            responseCode = 401,
            onProceed = { req -> capturedAuthHeader = req.header("Authorization") }
        )

        val response = interceptor.intercept(chain)

        assertEquals("Bearer mi-jwt-secreto", capturedAuthHeader)
        assertEquals(401, response.code)
        assertNull(tokenStore.getToken())
        assertFalse(tokenStore.isAuthenticated.value)
    }

    @Test
    fun `AuthInterceptor anota cuenta desactivada para mostrarla en el login`() {
        val tokenStore = InMemoryTokenStore("mi-jwt")
        val accessState = AccessState()
        val chain = FakeInterceptorChain(
            request = Request.Builder().url("http://10.0.2.2:8080/carga-uy/api/chofer/eventos").build(),
            responseCode = 401,
            body = """{"authenticated":false,"error":"ACCOUNT_DISABLED","message":"Tu cuenta fue desactivada."}""",
            onProceed = {}
        )

        val response = AuthInterceptor(tokenStore, accessState).intercept(chain)

        assertEquals(AccessRules.DISABLED_MESSAGE, accessState.loginNotice.value)
        assertNull(tokenStore.getToken())
        // El cuerpo se sigue pudiendo leer después del interceptor.
        assertTrue(response.body!!.string().contains("ACCOUNT_DISABLED"))
    }

    @Test
    fun `AuthInterceptor con token vencido anota sesion vencida`() {
        val accessState = AccessState()
        val chain = FakeInterceptorChain(
            request = Request.Builder().url("http://10.0.2.2:8080/carga-uy/api/chofer/viaje-asignado").build(),
            responseCode = 401,
            body = """{"authenticated":false,"error":"INVALID_TOKEN"}""",
            onProceed = {}
        )

        AuthInterceptor(InMemoryTokenStore("viejo"), accessState).intercept(chain)

        assertEquals(AccessRules.SESSION_EXPIRED_MESSAGE, accessState.loginNotice.value)
    }

    private class FakeInterceptorChain(
        private val request: Request,
        private val responseCode: Int,
        private val body: String = "{}",
        private val onProceed: (Request) -> Unit
    ) : okhttp3.Interceptor.Chain {
        override fun request(): Request = request

        override fun proceed(request: Request): okhttp3.Response {
            onProceed(request)
            return okhttp3.Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(responseCode)
                .message(if (responseCode == 401) "Unauthorized" else "OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }

        override fun connection(): okhttp3.Connection? = null
        override fun call(): okhttp3.Call = throw UnsupportedOperationException()
        override fun connectTimeoutMillis(): Int = 10_000
        override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        override fun readTimeoutMillis(): Int = 10_000
        override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        override fun writeTimeoutMillis(): Int = 10_000
        override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
    }
}
