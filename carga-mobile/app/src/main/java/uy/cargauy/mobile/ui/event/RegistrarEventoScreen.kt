package uy.cargauy.mobile.ui.event

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uy.cargauy.mobile.data.model.TripEventType
import uy.cargauy.mobile.data.model.TripStatus
import uy.cargauy.mobile.data.repository.InMemoryTripRepository
import uy.cargauy.mobile.data.repository.RegisterEventResult
import uy.cargauy.mobile.data.repository.TripRepository
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrarEventoScreen(
    repository: TripRepository = InMemoryTripRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val trip by repository.assignedTrip.collectAsState(initial = null)
    val availableTypes = remember(trip?.status) {
        when (trip?.status) {
            TripStatus.ASSIGNED -> listOf(
                TripEventType.TRIP_START,
                TripEventType.INCIDENT
            )
            TripStatus.IN_PROGRESS -> listOf(
                TripEventType.PARTIAL_LOAD,
                TripEventType.PARTIAL_UNLOAD,
                TripEventType.INCIDENT,
                TripEventType.TRIP_END
            )
            TripStatus.COMPLETED -> emptyList()
            null -> TripEventType.entries
        }
    }

    var selectedType by rememberSaveable {
        mutableStateOf(availableTypes.firstOrNull() ?: TripEventType.TRIP_START)
    }
    LaunchedEffect(availableTypes) {
        if (availableTypes.isNotEmpty() && selectedType !in availableTypes) {
            selectedType = availableTypes.first()
        }
    }

    var volumeText by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var photoLocalPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraTempPath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoPreview by remember { mutableStateOf<Bitmap?>(null) }
    var processingPhoto by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(photoLocalPath) {
        photoPreview = IncidentPhotoStorage.loadBitmap(photoLocalPath)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val tempPath = pendingCameraTempPath
        pendingCameraTempPath = null
        if (!captured || tempPath.isNullOrBlank()) {
            tempPath?.let { runCatching { File(it).delete() } }
            return@rememberLauncherForActivityResult
        }
        processingPhoto = true
        errorMessage = null
        scope.launch {
            val tempFile = File(tempPath)
            val savedPath = IncidentPhotoStorage.compressAndSaveFromUri(context, Uri.fromFile(tempFile))
            runCatching { tempFile.delete() }
            processingPhoto = false
            if (savedPath != null) {
                IncidentPhotoStorage.deleteFileQuietly(photoLocalPath)
                photoLocalPath = savedPath
            } else {
                errorMessage = "No se pudo procesar la foto tomada con la cámara."
            }
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { selectedUri ->
        if (selectedUri == null) return@rememberLauncherForActivityResult
        processingPhoto = true
        errorMessage = null
        scope.launch {
            val savedPath = IncidentPhotoStorage.compressAndSaveFromUri(context, selectedUri)
            processingPhoto = false
            if (savedPath != null) {
                IncidentPhotoStorage.deleteFileQuietly(photoLocalPath)
                photoLocalPath = savedPath
            } else {
                errorMessage = "No se pudo comprimir y guardar la imagen seleccionada."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Registrar Evento") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val statusLabel = when (trip?.status) {
                TripStatus.ASSIGNED -> "Estado actual: Asignado"
                TripStatus.IN_PROGRESS -> "Estado actual: En curso"
                TripStatus.COMPLETED -> "Estado actual: Finalizado"
                null -> "Seleccioná el tipo de evento:"
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.titleSmall
            )

            if (availableTypes.isEmpty()) {
                Text("El viaje ya está finalizado y no admite nuevos eventos.")
            } else {
                availableTypes.forEach { type ->
                    OutlinedButton(
                        onClick = {
                            selectedType = type
                            errorMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val prefix = if (selectedType == type) "● " else "○ "
                        Text(prefix + type.label)
                    }
                }

                if (selectedType == TripEventType.PARTIAL_LOAD || selectedType == TripEventType.PARTIAL_UNLOAD) {
                    OutlinedTextField(
                        value = volumeText,
                        onValueChange = { volumeText = it; errorMessage = null },
                        label = { Text("Volumen (toneladas)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedType == TripEventType.INCIDENT) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it; errorMessage = null },
                        label = { Text("Descripción del incidente") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                try {
                                    val (tempFile, tempUri) = IncidentPhotoStorage.createTempCameraDestination(context)
                                    pendingCameraTempPath = tempFile.absolutePath
                                    takePictureLauncher.launch(tempUri)
                                } catch (_: Exception) {
                                    errorMessage = "No se pudo abrir la cámara del dispositivo."
                                }
                            },
                            enabled = !saving && !processingPhoto,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sacar foto")
                        }

                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !saving && !processingPhoto,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Elegir foto")
                        }
                    }

                    if (processingPhoto) {
                        Text(
                            text = "Comprimiendo y guardando foto...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    photoLocalPath?.let { path ->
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                photoPreview?.let { bitmap ->
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Foto del incidente",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val sizeKb = IncidentPhotoStorage.fileSizeKb(path)
                                    val sizeSuffix = sizeKb?.let { " ($it KB)" }.orEmpty()
                                    Text(
                                        text = "Foto comprimida adjunta$sizeSuffix · Pendiente de subir",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(
                                        onClick = {
                                            IncidentPhotoStorage.deleteFileQuietly(path)
                                            photoLocalPath = null
                                            photoPreview = null
                                        }
                                    ) {
                                        Text("Quitar")
                                    }
                                }
                            }
                        }
                    }
                }

                errorMessage?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            val result = repository.registerEvent(
                                type = selectedType,
                                volume = volumeText.replace(',', '.').toDoubleOrNull(),
                                description = description.takeIf { it.isNotBlank() },
                                photoLocalPath = if (selectedType == TripEventType.INCIDENT) photoLocalPath else null
                            )
                            saving = false
                            when (result) {
                                is RegisterEventResult.Registered -> {
                                    if (selectedType != TripEventType.INCIDENT) {
                                        IncidentPhotoStorage.deleteFileQuietly(photoLocalPath)
                                    }
                                    onBack()
                                }
                                is RegisterEventResult.Invalid -> errorMessage = result.message
                            }
                        }
                    },
                    enabled = !saving && !processingPhoto,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Confirmar: ${selectedType.label}")
                }
            }

            OutlinedButton(
                onClick = {
                    IncidentPhotoStorage.deleteFileQuietly(photoLocalPath)
                    onBack()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancelar")
            }
        }
    }
}
