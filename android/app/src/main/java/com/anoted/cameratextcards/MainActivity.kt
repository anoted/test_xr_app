package com.anoted.cameratextcards

import android.Manifest.permission.BLUETOOTH
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : ComponentActivity() {
  private val reader: CameraTextViewModel by viewModels()
  private val permissionMutex = Mutex()
  private var wearablePermissionContinuation: CancellableContinuation<PermissionStatus>? = null

  private val androidPermissions =
      registerForActivityResult(RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) {
          Wearables.initialize(this)
          reader.startObserving()
        }
      }

  private val wearablePermission =
      registerForActivityResult(Wearables.RequestPermissionContract()) { result ->
        wearablePermissionContinuation?.resume(result.getOrDefault(PermissionStatus.Denied))
        wearablePermissionContinuation = null
      }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val ui by reader.uiState.collectAsState()
      MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          Column(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text("Camera Text Cards", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Reads text from the glasses camera and shows it as white cards on your Display glasses.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(ui.status, style = MaterialTheme.typography.labelLarge)
            if (!ui.isRegistered) {
              Button(enabled = ui.isSdkReady, onClick = { reader.register(this@MainActivity) }, modifier = Modifier.fillMaxWidth()) {
                Text("Connect Meta AI")
              }
            }
            Button(
                enabled = ui.isSdkReady && ui.isRegistered && !ui.isStarting && !ui.isStreaming,
                onClick = { reader.startReader(::requestWearablesPermission) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start glasses reader") }
            Button(
                enabled = ui.isStreaming && !ui.isScanning,
                onClick = reader::scanOnce,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (ui.isScanning) "Reading camera…" else "Read text now") }
            OutlinedButton(
                enabled = ui.isStreaming || ui.isStarting,
                onClick = reader::stopReader,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Stop reader") }
            Text(
                "Camera frames are processed on this phone. Only the recognized text is sent to the glasses display.",
                style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    androidPermissions.launch(arrayOf(BLUETOOTH, BLUETOOTH_CONNECT))
  }

  private suspend fun requestWearablesPermission(permission: Permission): PermissionStatus =
      permissionMutex.withLock {
        suspendCancellableCoroutine { continuation ->
          wearablePermissionContinuation = continuation
          continuation.invokeOnCancellation { wearablePermissionContinuation = null }
          wearablePermission.launch(permission)
        }
      }
}
