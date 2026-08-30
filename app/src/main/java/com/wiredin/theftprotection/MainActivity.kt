package com.wiredin.theftprotection

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.wiredin.theftprotection.ui.MainScreen
import com.wiredin.theftprotection.ui.MainViewModel
import com.wiredin.theftprotection.ui.theme.WiredInTheme
import com.wiredin.theftprotection.util.runtimePermissionsForCurrentSdk

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { _ ->
                // Re-check real permission state and re-attach the selected device now
                // that permission may actually be granted - fixes the bug where the app
                // would keep showing "Disconnected" forever if the initial connection
                // check happened to run before permission was granted.
                viewModel.onPermissionsResult()
            }

            LaunchedEffect(Unit) {
                permissionLauncher.launch(runtimePermissionsForCurrentSdk())
            }

            // Listen for explicit permission requests triggered from the UI (e.g. tapping
            // "Grant permission" on the device pill).
            val updatedLauncher = rememberUpdatedState(permissionLauncher)
            LaunchedEffect(Unit) {
                viewModel.permissionRequestEvents.collect {
                    updatedLauncher.value.launch(runtimePermissionsForCurrentSdk())
                }
            }

            // Re-check permission and re-attach every time the app comes back to the
            // foreground (covers granting permission via system Settings and returning).
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.onPermissionsResult()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            WiredInTheme {
                MainScreen(viewModel = viewModel)
            }
        }
    }
}
