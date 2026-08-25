package com.anoted.cameratextcards

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.RegistrationState
import com.meta.wearable.dat.display.Display
import com.meta.wearable.dat.display.addDisplay
import com.meta.wearable.dat.display.removeDisplay
import com.meta.wearable.dat.display.types.DisplayState
import com.meta.wearable.dat.display.views.FlexBoxBackground
import com.meta.wearable.dat.display.views.TextColor
import com.meta.wearable.dat.display.views.TextStyle
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class ReaderUiState(
    val isSdkReady: Boolean = false,
    val isRegistered: Boolean = false,
    val isStarting: Boolean = false,
    val isStreaming: Boolean = false,
    val isScanning: Boolean = false,
    val status: String = "Connect the app to Meta AI to begin.",
)

class CameraTextViewModel(application: Application) : AndroidViewModel(application) {
  private val _uiState = MutableStateFlow(ReaderUiState())
  val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()
  private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

  private var session: DeviceSession? = null
  private var camera: Camera? = null
  private var display: Display? = null
  private var sessionJob: Job? = null
  private var displayJob: Job? = null
  private var streamJob: Job? = null

  fun startObserving() {
    if (_uiState.value.isSdkReady) return
    _uiState.value = _uiState.value.copy(isSdkReady = true, status = "Ready to connect to Meta AI.")
    viewModelScope.launch {
      Wearables.registrationState.collect { state ->
        _uiState.value = _uiState.value.copy(
            isRegistered = state == RegistrationState.REGISTERED,
            status = if (state == RegistrationState.REGISTERED) "Meta AI connected. Start the glasses reader." else _uiState.value.status,
        )
      }
    }
  }

  fun register(activity: MainActivity) {
    Wearables.startRegistration(activity)
    _uiState.value = _uiState.value.copy(status = "Complete registration in Meta AI.")
  }

  fun startReader(requestCameraPermission: suspend (Permission) -> PermissionStatus) {
    if (_uiState.value.isStarting || _uiState.value.isStreaming) return
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isStarting = true, status = "Checking camera access…")
      var permissionGranted = false
      var permissionError: String? = null
      Wearables.checkPermissionStatus(Permission.CAMERA).fold(
          onSuccess = { permissionGranted = it == PermissionStatus.Granted },
          onFailure = { error, _ -> permissionError = error.description },
      )
      if (permissionError != null) {
        _uiState.value = _uiState.value.copy(isStarting = false, status = permissionError!!)
        return@launch
      }
      if (!permissionGranted) permissionGranted = requestCameraPermission(Permission.CAMERA) == PermissionStatus.Granted
      if (!permissionGranted) {
        _uiState.value = _uiState.value.copy(isStarting = false, status = "Camera permission was not granted in Meta AI.")
        return@launch
      }
      connectSession()
    }
  }

  private fun connectSession() {
    _uiState.value = _uiState.value.copy(status = "Connecting to glasses…")
    Wearables.createSession(AutoDeviceSelector()).fold(
        onSuccess = { newSession ->
          session = newSession
          sessionJob = viewModelScope.launch {
            newSession.state.collect { state ->
              when (state) {
                DeviceSessionState.STARTED -> attachDisplay(newSession)
                DeviceSessionState.STOPPED -> reset("Glasses session stopped.")
                else -> Unit
              }
            }
          }
          newSession.start()
        },
        onFailure = { error, _ -> reset("Could not connect: ${error.description}") },
    )
  }

  private fun attachDisplay(activeSession: DeviceSession) {
    if (display != null) return
    _uiState.value = _uiState.value.copy(status = "Preparing the glasses display…")
    activeSession.addDisplay().fold(
        onSuccess = { newDisplay ->
          display = newDisplay
          displayJob = viewModelScope.launch {
            newDisplay.state.collect { state ->
              if (state == DisplayState.STARTED) attachCamera(activeSession)
            }
          }
        },
        onFailure = { error, _ -> reset("Display unavailable: ${error.description}") },
    )
  }

  private fun attachCamera(activeSession: DeviceSession) {
    if (camera != null) return
    _uiState.value = _uiState.value.copy(status = "Starting glasses camera…")
    activeSession.addCamera(StreamConfiguration(videoQuality = VideoQuality.MEDIUM, frameRate = 12)).fold(
        onSuccess = { newCamera ->
          camera = newCamera
          streamJob = viewModelScope.launch {
            newCamera.stream.state.collect { state ->
              if (state == StreamState.STREAMING) {
                _uiState.value = _uiState.value.copy(isStarting = false, isStreaming = true, status = "Camera ready. Read text now.")
              }
            }
          }
          newCamera.stream.start().onFailure { error, _ -> reset("Camera failed: ${error.description}") }
        },
        onFailure = { error, _ -> reset("Camera unavailable: ${error.description}") },
    )
  }

  fun scanOnce() {
    val activeCamera = camera ?: return
    if (_uiState.value.isScanning) return
    _uiState.value = _uiState.value.copy(isScanning = true, status = "Reading text from camera…")
    activeCamera.stream.capturePhoto().fold(
        onSuccess = { photo ->
          viewModelScope.launch(Dispatchers.Default) {
            val cards = recognize(photo)
            withContext(Dispatchers.Main) {
              sendCards(cards)
              _uiState.value = _uiState.value.copy(
                  isScanning = false,
                  status = if (cards.isEmpty()) "No readable text found." else "Sent ${cards.size} text card(s) to the glasses.",
              )
            }
          }
        },
        onFailure = { error, _ ->
          _uiState.value = _uiState.value.copy(isScanning = false, status = "Photo capture failed: ${error.description}")
        },
    )
  }

  private suspend fun recognize(photo: PhotoData): List<String> {
    val bitmap = photo.toBitmap() ?: return emptyList()
    return try {
      recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().textBlocks
          .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
          .map { it.text.replace(Regex("\\s+"), " ").trim() }
          .filter { it.isNotEmpty() }
          .take(3)
    } finally {
      bitmap.recycle()
    }
  }

  private fun sendCards(cards: List<String>) {
    val activeDisplay = display ?: return
    viewModelScope.launch(Dispatchers.IO) {
      activeDisplay.sendContent {
        flexBox(direction = com.meta.wearable.dat.display.views.Direction.COLUMN, gap = 10) {
          flexBox(padding = 20, background = FlexBoxBackground.CARD) {
            text("LIVE TEXT", style = TextStyle.HEADING)
            text("From your glasses camera", style = TextStyle.META, color = TextColor.SECONDARY)
          }
          if (cards.isEmpty()) {
            flexBox(padding = 20, background = FlexBoxBackground.CARD) {
              text("No readable text found", style = TextStyle.BODY)
            }
          } else {
            cards.forEach { card ->
              flexBox(padding = 20, background = FlexBoxBackground.CARD) {
                text(card.take(160), style = TextStyle.BODY)
              }
            }
          }
        }
      }
    }
  }

  fun stopReader() {
    session?.removeDisplay()
    camera?.close()
    session?.stop()
    reset("Reader stopped.")
  }

  private fun reset(message: String) {
    streamJob?.cancel(); streamJob = null
    displayJob?.cancel(); displayJob = null
    sessionJob?.cancel(); sessionJob = null
    camera = null
    display = null
    session = null
    _uiState.value = _uiState.value.copy(isStarting = false, isStreaming = false, isScanning = false, status = message)
  }

  override fun onCleared() {
    stopReader()
    recognizer.close()
  }
}

private fun PhotoData.toBitmap(): Bitmap? = when (this) {
  is PhotoData.Bitmap -> bitmap
  is PhotoData.HEIC -> data.toBitmap()
}

private fun ByteBuffer.toBitmap(): Bitmap? {
  val copy = duplicate().apply { rewind() }
  val bytes = ByteArray(copy.remaining())
  copy.get(bytes)
  return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
