package uy.cargauy.mobile.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import uy.cargauy.mobile.CargaUyApp
import uy.cargauy.mobile.data.auth.AccessCheck
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.repository.RefreshResult
import uy.cargauy.mobile.ui.event.RegistrarEventoScreen
import uy.cargauy.mobile.ui.login.LoginScreen
import uy.cargauy.mobile.ui.trip.MiViajeScreen

@Composable
fun CargaUyNavHost(
    deepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val container = remember { (context.applicationContext as CargaUyApp).container }
    val authRepository = container.authRepository
    val repository = container.tripRepository
    val scope = rememberCoroutineScope()

    val isAuthenticated by authRepository.isAuthenticated.collectAsState()
    val syncStatus by repository.syncStatus.collectAsState(initial = SyncStatus.OK)
    var isOffline by remember { mutableStateOf(false) }
    val loginNotice by authRepository.accessState.loginNotice.collectAsState()
    val driverBlock by authRepository.accessState.driverBlock.collectAsState()

    // M16: revalida el acceso y, si sigue habilitado, actualiza el viaje y sincroniza.
    suspend fun revalidateAndRefresh() {
        val access = authRepository.revalidateAccess()
        // Si la sesión terminó, la navegación vuelve sola al login (se borró el token).
        if (access.endsSession || access.blocksDriver) return
        val result = repository.refreshAssignedTrip()
        isOffline = (result == RefreshResult.OFFLINE)
        container.syncScheduler.scheduleSync()
    }

    val startDestination = remember {
        if (authRepository.isAuthenticated.value && deepLinkUri == null) {
            AppRoutes.MI_VIAJE
        } else {
            AppRoutes.LOGIN
        }
    }

    // Si llega un deep link cargauy://login?... mientras está en otra pantalla, ir a LOGIN para procesarlo
    LaunchedEffect(deepLinkUri) {
        if (deepLinkUri != null) {
            val currentRoute = navController.currentDestination?.route
            if (currentRoute != null && currentRoute != AppRoutes.LOGIN) {
                navController.navigate(AppRoutes.LOGIN) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    // Si en cualquier petición el servidor responde 401 (el interceptor borra el token o
    // el repositorio marca NEEDS_LOGIN), redirigir automáticamente a la pantalla de Login
    // sin descartar los eventos locales pendientes (contrato en docs/auth.md).
    LaunchedEffect(isAuthenticated, syncStatus) {
        if (!isAuthenticated || syncStatus == SyncStatus.NEEDS_LOGIN) {
            if (syncStatus == SyncStatus.NEEDS_LOGIN) {
                authRepository.endSessionByServer()
            }
            val currentRoute = navController.currentDestination?.route
            if (currentRoute != null && currentRoute != AppRoutes.LOGIN) {
                navController.navigate(AppRoutes.LOGIN) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    // Un 403 puede ser porque ya no es chofer o no tiene empresa: GET /auth/me lo aclara (M15).
    LaunchedEffect(syncStatus) {
        if (syncStatus == SyncStatus.FORBIDDEN && authRepository.isAuthenticated.value) {
            authRepository.revalidateAccess()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(AppRoutes.LOGIN) {
            LoginScreen(
                authRepository = authRepository,
                deepLinkUri = deepLinkUri,
                onDeepLinkConsumed = onDeepLinkConsumed,
                notice = loginNotice,
                onLoginSuccess = {
                    navController.navigate(AppRoutes.MI_VIAJE) {
                        popUpTo(AppRoutes.LOGIN) { inclusive = true }
                    }
                }
            )
        }
        composable(AppRoutes.MI_VIAJE) {
            // Al entrar: actualizar el viaje desde el servidor (sin red, se muestra lo guardado)
            // y enviar lo que haya quedado pendiente.
            LaunchedEffect(Unit) {
                revalidateAndRefresh()
            }
            MiViajeScreen(
                repository = repository,
                isOffline = isOffline,
                userEmail = authRepository.currentUserEmail(),
                sessionExpiresAt = authRepository.sessionExpiresAt(),
                accessBlock = driverBlock,
                onRetryAccess = { scope.launch { revalidateAndRefresh() } },
                onRefreshResult = { result ->
                    isOffline = (result == RefreshResult.OFFLINE)
                    if (result == RefreshResult.FORBIDDEN) {
                        scope.launch { authRepository.revalidateAccess() }
                    } else {
                        container.syncScheduler.scheduleSync()
                    }
                },
                onNavigateToRegistrarEvento = {
                    navController.navigate(AppRoutes.REGISTRAR_EVENTO)
                },
                onLogout = {
                    scope.launch {
                        repository.onLogout()
                        authRepository.logout()
                        isOffline = false
                        navController.navigate(AppRoutes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }
        composable(AppRoutes.REGISTRAR_EVENTO) {
            RegistrarEventoScreen(
                repository = repository,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
