package uy.cargauy.mobile.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lo último que se supo del acceso del chofer (M15 y M16). Lo alimentan el `AuthInterceptor`
 * (cualquier 401) y [AuthRepository.revalidateAccess] (`GET /auth/me`), y lo leen las pantallas:
 * - [loginNotice]: por qué se volvió al login ("cuenta desactivada", "sesión vencida").
 * - [driverBlock]: la sesión sigue, pero ya no es chofer o no tiene empresa.
 */
class AccessState {

    private val _loginNotice = MutableStateFlow<String?>(null)
    val loginNotice: StateFlow<String?> = _loginNotice.asStateFlow()

    private val _driverBlock = MutableStateFlow<AccessCheck?>(null)
    val driverBlock: StateFlow<AccessCheck?> = _driverBlock.asStateFlow()

    fun record(check: AccessCheck) {
        when {
            check.endsSession -> {
                // "Cuenta desactivada" es más específico: no lo pisa un 401 posterior de otro pedido.
                if (_loginNotice.value != AccessRules.DISABLED_MESSAGE) {
                    _loginNotice.value = AccessRules.message(check)
                }
                _driverBlock.value = null
            }
            check.blocksDriver -> _driverBlock.value = check
            check == AccessCheck.Granted -> _driverBlock.value = null
            else -> Unit // Unknown: se mantiene lo último que se supo.
        }
    }

    /** Al iniciar sesión de nuevo o al cerrar sesión a mano. */
    fun reset() {
        _loginNotice.value = null
        _driverBlock.value = null
    }
}
