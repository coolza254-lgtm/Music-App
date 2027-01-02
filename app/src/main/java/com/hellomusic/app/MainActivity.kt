package com.hellomusic.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hellomusic.app.ui.HelloMusicApp
import com.hellomusic.app.ui.theme.HelloMusicTheme
import com.hellomusic.app.ui.viewmodel.HelloMusicViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: HelloMusicViewModel by viewModels {
        val app = application as HelloMusicApplication
        HelloMusicViewModel.Factory(
            app.repository,
            app.playbackController,
            app.appUpdater,
            app.appPreferences,
            app.audioDeviceMonitor,
            app.outputAudioMonitor
        )
    }

    private var hasAudioPermission by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        hasAudioPermission = checkAudioPermission()
        if (hasAudioPermission) {
            viewModel.loadLibraryOnStartup()
        }
        viewModel.checkForUpdates(silent = true)

        setContent {
            HelloMusicTheme {
                val pendingWrite by viewModel.pendingWritePermission.collectAsStateWithLifecycle()
                val pendingDelete by viewModel.pendingDeletePermission.collectAsStateWithLifecycle()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val audioGranted = results[requiredAudioPermission()] == true || checkAudioPermission()
                    hasAudioPermission = audioGranted
                    if (audioGranted) {
                        viewModel.refreshLibrary(triggerMediaRescan = true)
                    }
                }

                val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    viewModel.refreshOutputMonitor()
                }

                val companionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onCompanionAssociationResult(result.resultCode == Activity.RESULT_OK)
                }

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { treeUri ->
                    if (treeUri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                treeUri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        }.onFailure {
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    treeUri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                        }
                        viewModel.addCustomFolderUri(treeUri)
                    }
                }

                val writeRequestLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
                }

                val deleteRequestLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onDeletePermissionResult(result.resultCode == Activity.RESULT_OK)
                }

                LaunchedEffect(pendingWrite) {
                    pendingWrite?.let { pending ->
                        writeRequestLauncher.launch(
                            IntentSenderRequest.Builder(pending.intentSender).build()
                        )
                    }
                }

                LaunchedEffect(pendingDelete) {
                    pendingDelete?.let { pending ->
                        deleteRequestLauncher.launch(
                            IntentSenderRequest.Builder(pending.intentSender).build()
                        )
                    }
                }

                LaunchedEffect(Unit) {
                    if (!hasAudioPermission) {
                        permissionLauncher.launch(requiredStartupPermissions())
                    }
                }

                HelloMusicApp(
                    viewModel = viewModel,
                    hasAudioPermission = hasAudioPermission,
                    onRequestAudioPermission = {
                        permissionLauncher.launch(requiredStartupPermissions())
                    },
                    onRequestBluetoothPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            viewModel.refreshOutputMonitor()
                        }
                    },
                    onAssociateBluetoothDevice = {
                        viewModel.requestCompanionAssociation { intentSender ->
                            companionLauncher.launch(
                                IntentSenderRequest.Builder(intentSender).build()
                            )
                        }
                    },
                    onPickMusicFolder = {
                        folderPickerLauncher.launch(null)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAudioDevice()
        viewModel.refreshOutputMonitor()
        val grantedNow = checkAudioPermission()
        if (grantedNow && !hasAudioPermission) {
            hasAudioPermission = true
            viewModel.refreshLibrary(triggerMediaRescan = true)
        }
    }

    private fun requiredAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    private fun requiredStartupPermissions(): Array<String> {
        return buildList {
            add(requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    private fun checkAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }
}
