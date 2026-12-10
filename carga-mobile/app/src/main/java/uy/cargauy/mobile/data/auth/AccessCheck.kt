package uy.cargauy.mobile.data.auth

import com.google.gson.JsonParser
import uy.cargauy.mobile.data.remote.AuthenticatedUserDto

/**
 * Resultado de revalidar el acceso del chofer con `GET /auth/me` (M15 y M16).
 * Contrato: docs/api/usuarios.md, sección 4 (revocación efectiva, U3).
 */
sealed interface AccessCheck {
    /** Cuenta activa, con rol DRIVER y empresa. */
    data object Granted : AccessCheck

    /** Sin conexión o error del servidor: se sigue con lo guardado y se vuelve a revisar más tarde. */
    data object Unknown : AccessCheck

    /** 401 ACCOUNT_DISABLED: hay que volver al login. */
    data object Disabled : AccessCheck

    /** 401 por token vencido, inválido o ausente: hay que volver al login. */
    data object SessionExpired : AccessCheck

    /** La cuenta sigue activa, pero ya no tiene el rol DRIVER. No se cierra la sesión. */
    data object NotDriver : AccessCheck

    /** Tiene el rol DRIVER, pero no pertenece a ninguna empresa. No se cierra la sesión. */
    data object NoCompany : AccessCheck

    /** Casos en que la app vuelve al login (el token ya no sirve). */
    val endsSession: Boolean get() = this == Disabled || this == SessionExpired

    /** Casos en que la sesión sigue, pero el chofer no puede trabajar con la app. */
    val blocksDriver: Boolean get() = this == NotDriver || this == NoCompany
}

object AccessRules {

    const val ACCOUNT_DISABLED = "ACCOUNT_DISABLED"

    const val DISABLED_MESSAGE = "Tu cuenta fue desactivada. Comunicate con un administrador."
    const val SESSION_EXPIRED_MESSAGE = "Tu sesión venció. Iniciá sesión nuevamente."
    const val NOT_DRIVER_MESSAGE = "Ya no tenés acceso como chofer."
    const val NO_COMPANY_MESSAGE = "Tu usuario no está asociado a ninguna empresa."
    const val PENDING_KEPT_MESSAGE = "Tus eventos sin enviar quedan guardados y se envían cuando se te vuelva a habilitar."

    /** Evalúa la respuesta 200 de `GET /auth/me`. */
    fun fromUser(user: AuthenticatedUserDto): AccessCheck = when {
        user.active == false -> AccessCheck.Disabled
        AuthRepository.DRIVER_ROLE !in user.roles.orEmpty() -> AccessCheck.NotDriver
        user.companyId == null -> AccessCheck.NoCompany
        else -> AccessCheck.Granted
    }

    /** Evalúa un 401 a partir del campo `error` del cuerpo. */
    fun fromUnauthorized(errorCode: String?): AccessCheck =
        if (errorCode == ACCOUNT_DISABLED) AccessCheck.Disabled else AccessCheck.SessionExpired

    /** Lee el campo `error` de un cuerpo de error JSON, o null si no se puede. */
    fun errorCode(body: String?): String? = try {
        body?.let { JsonParser.parseString(it).asJsonObject.get("error") }
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
    } catch (_: Exception) {
        null
    }

    /** Mensaje para el chofer, o null si no hay nada que avisar. */
    fun message(check: AccessCheck): String? = when (check) {
        AccessCheck.Disabled -> DISABLED_MESSAGE
        AccessCheck.SessionExpired -> SESSION_EXPIRED_MESSAGE
        AccessCheck.NotDriver -> "$NOT_DRIVER_MESSAGE $PENDING_KEPT_MESSAGE"
        AccessCheck.NoCompany -> "$NO_COMPANY_MESSAGE $PENDING_KEPT_MESSAGE"
        AccessCheck.Granted, AccessCheck.Unknown -> null
    }
}
