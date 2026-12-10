package uy.cargauy.mobile.ui.trip

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uy.cargauy.mobile.data.auth.AccessCheck
import uy.cargauy.mobile.data.auth.AccessRules
import uy.cargauy.mobile.data.auth.SessionExpiry
import uy.cargauy.mobile.data.model.SyncState
import uy.cargauy.mobile.data.model.SyncStatus
import uy.cargauy.mobile.data.model.TripEventRecord
import uy.cargauy.mobile.data.model.TripStatus
import uy.cargauy.mobile.data.repository.EventValidator
import uy.cargauy.mobile.data.repository.InMemoryTripRepository
import uy.cargauy.mobile.data.repository.RefreshResult
import uy.cargauy.mobile.data.repository.TripNotice
import uy.cargauy.mobile.data.repository.TripRepository
import uy.cargauy.mobile.sync.EventSyncer
import uy.cargauy.mobile.ui.event.IncidentPhotoStorage
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiViajeScreen(
    repository: TripRepository = InMemoryTripRepository,
    isOffline: Boolean = false,
    userEmail: String? = null,
    sessionExpiresAt: Instant? = null,
    accessBlock: AccessCheck? = null,
    onRetryAccess: () -> Unit = {},
    onRefreshResult: (RefreshResult) -> Unit = {},
    onNavigateToRegistrarEvento: () -> Unit,
    onLogout: () -> Unit,
    onRenewSession: () -> Unit = onLogout
) {
    // Aviso de vencimiento de sesión (M14): se recalcula cada minuto, sin necesidad de conexión.
    val sessionWarning by produceState(
        initialValue = SessionExpiry.warning(sessionExpiresAt, Instant.now()),
        key1 = sessionExpiresAt
    ) {
        while (true) {
            value = SessionExpiry.warning(sessionExpiresAt, Instant.now())
            delay(60_000)
        }
    }
    val trip by repository.assignedTrip.collectAsState(initial = null)
    val pendingEvents by repository.pendingEvents.collectAsState(initial = emptyList())
    val rejectedEvents by repository.rejectedEvents.collectAsState(initial = emptyList())
    val tripEvents by repository.tripEvents.collectAsState(initial = emptyList())
    val syncStatus by repository.syncStatus.collectAsState(initial = SyncStatus.OK)
    val tripNotice by repository.tripNotice.collectAsState(initial = null)
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val hasPendingOrOffline = isOffline || pendingEvents.isNotEmpty() || syncStatus != SyncStatus.OK

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Mi Viaje Asignado")
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                },
                actions = {
                    TextButton(
                        enabled = !refreshing,
                        onClick = {
                            refreshing = true
                            scope.launch {
                                val res = repository.refreshAssignedTrip()
                                refreshing = false
                                onRefreshResult(res)
                            }
                        }
                    ) {
                        Text(if (refreshing) "Actualizando..." else "Actualizar")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Indicador "sin conexión / pendientes de enviar" y estado de sincronización (M3 + M6)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (hasPendingOrOffline) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val connectionLabel = if (isOffline) "Sin conexión (modo local)" else "Conectado"
                        Text(
                            text = "$connectionLabel · Pendientes de enviar: ${pendingEvents.size}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    when (syncStatus) {
                        SyncStatus.OK -> Unit
                        SyncStatus.NEEDS_LOGIN -> Text(
                            text = "Tu sesión venció (401). Iniciá sesión nuevamente para sincronizar los pendientes.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        // Si se sabe el motivo (M16), lo explica el aviso de acceso de abajo.
                        SyncStatus.FORBIDDEN -> if (accessBlock == null) Text(
                            text = "Tu usuario no tiene permisos para sincronizar este viaje (403).",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        SyncStatus.ERROR -> Text(
                            text = "Hubo un error al sincronizar algunos eventos con el servidor.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Aviso de acceso revocado (M15 y M16): ya no es chofer o no tiene empresa.
            accessBlock?.let { block ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = AccessRules.message(block).orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        OutlinedButton(onClick = onRetryAccess, modifier = Modifier.fillMaxWidth()) {
                            Text("Volver a verificar")
                        }
                    }
                }
            }

            // Aviso de cambios del viaje en el servidor (M10)
            tripNotice?.let { notice ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = tripNoticeText(notice), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { repository.dismissTripNotice() }) {
                            Text("Entendido")
                        }
                    }
                }
            }

            // Aviso de vencimiento de sesión (M14). Si el acceso está cortado, no suma otro aviso.
            sessionWarning?.takeIf { accessBlock == null }?.let { warning ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (warning) {
                                is SessionExpiry.Warning.ExpiresSoon ->
                                    "Tu sesión vence en ${SessionExpiry.format(warning.remaining)}. " +
                                        "Si vas a estar sin conexión, volvé a iniciar sesión antes de salir."
                                SessionExpiry.Warning.Expired ->
                                    "Tu sesión venció. Los eventos se siguen guardando y se envían " +
                                        "cuando vuelvas a iniciar sesión con conexión."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = onRenewSession, modifier = Modifier.fillMaxWidth()) {
                            Text("Volver a iniciar sesión")
                        }
                    }
                }
            }

            // Exposición de eventos REJECTED por reglas de negocio del servidor
            if (rejectedEvents.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Eventos rechazados por el servidor (${rejectedEvents.size}):",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        rejectedEvents.forEach { rejected ->
                            val reason = when (rejected.lastError) {
                                null -> "Rechazado por regla de negocio"
                                EventSyncer.TRIP_NOT_ASSIGNED_REASON -> "el viaje ya no está asignado a vos"
                                else -> rejected.lastError
                            }
                            Text(
                                text = "• ${rejected.type.label}: $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            val currentTrip = trip
            if (currentTrip == null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "No tenés ningún viaje asignado en este momento.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            } else {
                val onBoardVolume = EventValidator.currentOnBoardVolume(currentTrip, pendingEvents)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Guía #${currentTrip.guideId} — Estado: ${currentTrip.status.toSpanishLabel()}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Origen: ${currentTrip.origin}")
                        Text("Destino: ${currentTrip.destination}")
                        Text("Rubro: ${currentTrip.clientIndustry}")
                        Text("Volumen en guía: ${currentTrip.cargoVolume} t (a bordo actual: $onBoardVolume t)")
                        Text("Fecha: ${currentTrip.guideAt}")
                        Spacer(modifier = Modifier.height(6.dp))
                        val capacitySuffix = currentTrip.loadCapacity?.let { " · Capacidad máx: $it t" }.orEmpty()
                        Text(
                            text = "Vehículo: ${currentTrip.licensePlate} (${currentTrip.vehicleModel})$capacitySuffix",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Button(
                    onClick = onNavigateToRegistrarEvento,
                    enabled = currentTrip.status != TripStatus.COMPLETED && accessBlock == null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (currentTrip.status == TripStatus.COMPLETED) {
                            "Viaje finalizado"
                        } else {
                            "Registrar Evento del Viaje"
                        }
                    )
                }

                if (tripEvents.isNotEmpty()) {
                    Text(
                        text = "Detalle de eventos del viaje (${tripEvents.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    tripEvents.forEach { event ->
                        TripEventDetailCard(event = event)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cerrar sesión")
            }
        }
    }
}

@Composable
private fun TripEventDetailCard(event: TripEventRecord) {
    var bitmap by remember(event.photoLocalPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(event.photoLocalPath) {
        bitmap = IncidentPhotoStorage.loadBitmap(event.photoLocalPath)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = event.type.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = event.syncState.toSpanishLabel(),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            event.volume?.let { vol ->
                Text(
                    text = "Volumen: $vol t",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            event.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = "Descripción: $desc",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (!event.photoLocalPath.isNullOrBlank()) {
                bitmap?.let { img ->
                    Image(
                        bitmap = img.asImageBitmap(),
                        contentDescription = "Foto del incidente",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentScale = ContentScale.Crop
                    )
                }
                val photoStatus = if (event.photoPendingUpload) {
                    "Foto guardada en el dispositivo · Pendiente de subir"
                } else {
                    "Foto adjunta"
                }
                Text(
                    text = photoStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

private fun SyncState.toSpanishLabel(): String = when (this) {
    SyncState.PENDING -> "Pendiente de envío"
    SyncState.SENT -> "Enviado"
    SyncState.REJECTED -> "Rechazado"
}

private fun tripNoticeText(notice: TripNotice): String = when (notice) {
    is TripNotice.Reassigned ->
        if (notice.pendingForPrevious > 0) {
            "Tu empresa te asignó un viaje nuevo. Tenías ${notice.pendingForPrevious} evento(s) sin enviar " +
                "del viaje anterior: se van a intentar enviar igual."
        } else {
            "Tu empresa te asignó un viaje nuevo."
        }
    is TripNotice.Unassigned ->
        "Este viaje ya no está asignado a vos. Tenías ${notice.pending} evento(s) sin enviar: " +
            "se van a intentar enviar igual, pero no podés registrar eventos nuevos."
    TripNotice.Modified ->
        "Tu empresa modificó los datos de este viaje. Revisá origen, destino, fecha y vehículo."
}

private fun TripStatus.toSpanishLabel(): String = when (this) {
    TripStatus.ASSIGNED -> "Asignado"
    TripStatus.IN_PROGRESS -> "En curso"
    TripStatus.COMPLETED -> "Finalizado"
}
