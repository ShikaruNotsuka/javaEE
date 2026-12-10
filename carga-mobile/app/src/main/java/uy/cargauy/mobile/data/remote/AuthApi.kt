package uy.cargauy.mobile.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * Endpoints de autenticación en el componente central (contrato B1 en docs/auth.md).
 */
interface AuthApi {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<AuthResponseDto>

    @GET("auth/me")
    suspend fun me(): Response<AuthenticatedUserDto>

    /** CU-01: canjea el código de un solo uso del deep link de gub.uy por el token. */
    @POST("auth/gubuy/exchange")
    suspend fun exchangeGubUyCode(@Body request: GubUyExchangeRequestDto): Response<AuthResponseDto>
}

data class GubUyExchangeRequestDto(
    val code: String
)

data class LoginRequestDto(
    val email: String,
    val password: String
)

data class AuthResponseDto(
    val authenticated: Boolean?,
    val message: String?,
    val error: String?,
    val token: String?,
    val tokenType: String?,
    val expiresIn: Long?,
    val user: AuthenticatedUserDto?
)

data class AuthenticatedUserDto(
    val id: Long?,
    val email: String?,
    val nationalId: String?,
    val active: Boolean?,
    val roles: List<String>?,
    val companyId: Long?
)

/**
 * API de autenticación simulada para desarrollo sin backend (cuando BuildConfig.USE_FAKE_API = true)
 * o como respaldo en el emulador con el chofer demo.
 */
class FakeAuthApi : AuthApi {

    override suspend fun login(request: LoginRequestDto): Response<AuthResponseDto> {
        val email = request.email.trim()
        val password = request.password
        if (email.isBlank() || !email.contains("@") || password.isBlank()) {
            val body = """{"authenticated":false,"error":"VALIDATION_ERROR","message":"Ingresá un correo válido y contraseña."}"""
                .toResponseBody(JSON)
            return Response.error(400, body)
        }
        if (password == "wrong" || password.length < 4) {
            val body = """{"authenticated":false,"error":"INVALID_CREDENTIALS","message":"Email o contraseña incorrectos."}"""
                .toResponseBody(JSON)
            return Response.error(401, body)
        }
        val user = AuthenticatedUserDto(
            id = 7L,
            email = email,
            nationalId = "12345678",
            active = true,
            roles = listOf("DRIVER"),
            companyId = 3L
        )
        return Response.success(
            AuthResponseDto(
                authenticated = true,
                message = "Login correcto.",
                error = null,
                token = "$DEMO_TOKEN_PREFIX${email.hashCode().toUInt()}",
                tokenType = "Bearer",
                expiresIn = 43200L,
                user = user
            )
        )
    }

    override suspend fun exchangeGubUyCode(request: GubUyExchangeRequestDto): Response<AuthResponseDto> {
        if (request.code.isBlank()) {
            val body = """{"authenticated":false,"error":"INVALID_CREDENTIALS","message":"El código de ingreso no es válido o venció."}"""
                .toResponseBody(JSON)
            return Response.error(401, body)
        }
        return login(LoginRequestDto(email = "chofer.gubuy@demo.uy", password = "gubuy"))
    }

    override suspend fun me(): Response<AuthenticatedUserDto> {
        return Response.success(
            AuthenticatedUserDto(
                id = 7L,
                email = "chofer@demo.uy",
                nationalId = "12345678",
                active = true,
                roles = listOf("DRIVER"),
                companyId = 3L
            )
        )
    }

    companion object {
        /** Prefijo de los tokens simulados: no los conoce ningún servidor. */
        const val DEMO_TOKEN_PREFIX = "demo-jwt-token-"
        private val JSON = "application/json".toMediaType()
    }
}
