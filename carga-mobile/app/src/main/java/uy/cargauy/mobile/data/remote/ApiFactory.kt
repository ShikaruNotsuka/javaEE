package uy.cargauy.mobile.data.remote

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import uy.cargauy.mobile.data.auth.AccessRules
import uy.cargauy.mobile.data.auth.AccessState
import uy.cargauy.mobile.data.auth.TokenStore
import java.util.UUID
import java.util.concurrent.TimeUnit

object ApiFactory {

    fun createOkHttpClient(tokenStore: TokenStore, accessState: AccessState? = null): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(CorrelationIdInterceptor())
            .addInterceptor(AuthInterceptor(tokenStore, accessState))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

    fun createRetrofit(baseUrl: String, tokenStore: TokenStore, accessState: AccessState? = null): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(createOkHttpClient(tokenStore, accessState))
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    fun createAuthApi(baseUrl: String, tokenStore: TokenStore, accessState: AccessState? = null): AuthApi =
        createRetrofit(baseUrl, tokenStore, accessState).create(AuthApi::class.java)

    fun createChoferApi(baseUrl: String, tokenStore: TokenStore, accessState: AccessState? = null): ChoferApi =
        createRetrofit(baseUrl, tokenStore, accessState).create(ChoferApi::class.java)
}

/**
 * Interceptor de autenticación (M2 · contrato en docs/auth.md):
 * 1. Agrega `Authorization: Bearer <token>` a las peticiones salientes cuando hay sesión.
 * 2. Si el servidor responde `401 Unauthorized` en un endpoint protegido, borra el token
 *    para que la navegación devuelva al usuario a la pantalla de Login.
 * 3. Antes de borrarlo, anota en [accessState] el motivo (`ACCOUNT_DISABLED` o sesión vencida)
 *    para que el login se lo muestre al chofer (M15).
 */
class AuthInterceptor(
    private val tokenStore: TokenStore,
    private val accessState: AccessState? = null
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val isPublicAuthEndpoint = path.endsWith("/auth/login") || path.endsWith("/auth/signup")

        val token = tokenStore.getToken()
        val request = if (token.isNullOrBlank() || isPublicAuthEndpoint) {
            original
        } else {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }

        val response = chain.proceed(request)
        if (response.code == 401 && !isPublicAuthEndpoint) {
            val body = runCatching { response.peekBody(MAX_ERROR_BODY).string() }.getOrNull()
            accessState?.record(AccessRules.fromUnauthorized(AccessRules.errorCode(body)))
            tokenStore.clear()
        }
        return response
    }

    private companion object {
        const val MAX_ERROR_BODY = 4096L
    }
}

/**
 * Identificador de correlación por request, para seguir una operación a través de
 * móvil, componente central y nodos (letra: observabilidad y trazado distribuido).
 */
class CorrelationIdInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER) != null) return chain.proceed(original)
        return chain.proceed(original.newBuilder().header(HEADER, UUID.randomUUID().toString()).build())
    }

    companion object {
        const val HEADER = "X-Correlation-ID"
    }
}
