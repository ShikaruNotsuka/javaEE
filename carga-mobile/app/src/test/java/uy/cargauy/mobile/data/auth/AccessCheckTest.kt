package uy.cargauy.mobile.data.auth

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response
import uy.cargauy.mobile.data.remote.AuthApi
import uy.cargauy.mobile.data.remote.AuthResponseDto
import uy.cargauy.mobile.data.remote.AuthenticatedUserDto
import uy.cargauy.mobile.data.remote.FakeAuthApi
import uy.cargauy.mobile.data.remote.GubUyExchangeRequestDto
import uy.cargauy.mobile.data.remote.LoginRequestDto
import java.io.IOException

/** Revalidación del acceso con GET /auth/me (M15 y M16, contrato en docs/api/usuarios.md §4). */
class AccessCheckTest {

    private val driver = AuthenticatedUserDto(
        id = 7L, email = "chofer@demo.uy", nationalId = "12345678",
        active = true, roles = listOf("DRIVER"), companyId = 3L
    )

    private class MeApi(private val me: suspend () -> Response<AuthenticatedUserDto>) : AuthApi {
        override suspend fun login(request: LoginRequestDto): Response<AuthResponseDto> =
            throw UnsupportedOperationException()

        override suspend fun me(): Response<AuthenticatedUserDto> = me.invoke()

        override suspend fun exchangeGubUyCode(request: GubUyExchangeRequestDto): Response<AuthResponseDto> =
            throw UnsupportedOperationException()
    }

    private fun unauthorized(error: String): Response<AuthenticatedUserDto> =
        Response.error(
            401,
            """{"authenticated":false,"error":"$error"}""".toResponseBody("application/json".toMediaType())
        )

    private fun repo(tokenStore: TokenStore, me: suspend () -> Response<AuthenticatedUserDto>) =
        AuthRepository(MeApi(me), tokenStore)

    @Test
    fun `chofer activo con empresa mantiene el acceso`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { Response.success(driver) }

        assertEquals(AccessCheck.Granted, repo.revalidateAccess())
        assertEquals("jwt", tokens.getToken())
        assertNull(repo.accessState.driverBlock.value)
    }

    @Test
    fun `cuenta desactivada borra el token y avisa en el login`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { unauthorized("ACCOUNT_DISABLED") }

        assertEquals(AccessCheck.Disabled, repo.revalidateAccess())
        assertNull(tokens.getToken())
        assertEquals(AccessRules.DISABLED_MESSAGE, repo.accessState.loginNotice.value)
    }

    @Test
    fun `token vencido borra el token y avisa que la sesion vencio`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { unauthorized("INVALID_TOKEN") }

        assertEquals(AccessCheck.SessionExpired, repo.revalidateAccess())
        assertNull(tokens.getToken())
        assertEquals(AccessRules.SESSION_EXPIRED_MESSAGE, repo.accessState.loginNotice.value)
    }

    @Test
    fun `sin rol DRIVER no cierra la sesion pero bloquea al chofer`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { Response.success(driver.copy(roles = listOf("RESPONSIBLE"))) }

        assertEquals(AccessCheck.NotDriver, repo.revalidateAccess())
        assertEquals("jwt", tokens.getToken())
        assertEquals(AccessCheck.NotDriver, repo.accessState.driverBlock.value)
    }

    @Test
    fun `sin empresa no cierra la sesion pero bloquea al chofer`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { Response.success(driver.copy(companyId = null)) }

        assertEquals(AccessCheck.NoCompany, repo.revalidateAccess())
        assertEquals("jwt", tokens.getToken())
        assertEquals(AccessCheck.NoCompany, repo.accessState.driverBlock.value)
    }

    @Test
    fun `si se le devuelve el rol se levanta el bloqueo`() = runBlocking {
        var roles = emptyList<String>()
        val repo = repo(InMemoryTokenStore("jwt")) { Response.success(driver.copy(roles = roles)) }
        repo.revalidateAccess()

        roles = listOf("DRIVER")

        assertEquals(AccessCheck.Granted, repo.revalidateAccess())
        assertNull(repo.accessState.driverBlock.value)
    }

    @Test
    fun `sin conexion se mantiene la sesion y lo ultimo que se sabia`() = runBlocking {
        val tokens = InMemoryTokenStore("jwt")
        val repo = repo(tokens) { throw IOException("sin red") }

        assertEquals(AccessCheck.Unknown, repo.revalidateAccess())
        assertEquals("jwt", tokens.getToken())
        assertNull(repo.accessState.loginNotice.value)
    }

    @Test
    fun `sin token no consulta al servidor`() = runBlocking {
        var called = false
        val repo = repo(InMemoryTokenStore()) { called = true; Response.success(driver) }

        assertEquals(AccessCheck.SessionExpired, repo.revalidateAccess())
        assertFalse(called)
    }

    @Test
    fun `cuenta desactivada no se pisa con un 401 posterior`() {
        val state = AccessState()
        state.record(AccessCheck.Disabled)
        state.record(AccessCheck.SessionExpired)

        assertEquals(AccessRules.DISABLED_MESSAGE, state.loginNotice.value)
    }

    @Test
    fun `al volver a iniciar sesion se limpian los avisos`() = runBlocking {
        val repo = AuthRepository(FakeAuthApi(), InMemoryTokenStore())
        repo.accessState.record(AccessCheck.Disabled)

        repo.login("chofer@demo.uy", "123456")

        assertNull(repo.accessState.loginNotice.value)
    }

    @Test
    fun `un intento de login fallido reemplaza el aviso con la respuesta del servidor`() = runBlocking {
        val repo = AuthRepository(FakeAuthApi(), InMemoryTokenStore())
        repo.accessState.record(AccessCheck.Disabled)

        repo.login("chofer@demo.uy", "wrong")

        assertNull(repo.accessState.loginNotice.value)
    }

    @Test
    fun `lee el codigo de error del cuerpo`() {
        assertEquals("ACCOUNT_DISABLED", AccessRules.errorCode("""{"error":"ACCOUNT_DISABLED"}"""))
        assertNull(AccessRules.errorCode("no es json"))
        assertNull(AccessRules.errorCode(null))
    }
}
