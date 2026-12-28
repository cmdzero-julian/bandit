package com.cmdzero.bandit

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import com.cmdzero.bandit.ui.BanditApp
import com.cmdzero.bandit.ui.BanditViewModel
import com.cmdzero.bandit.ui.theme.BanditTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BanditViewModel by viewModels()
    private var hasBlePermissions by mutableStateOf(false)

    private val requiredBlePermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasBlePermissions = results.values.all { it }
        if (hasBlePermissions) {
            viewModel.startScan()
        } else {
            viewModel.showToast("Bluetooth permission is needed to find your ring")
        }
    }

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.refreshHealthConnectStatus()
        viewModel.showToast("Health Connect permissions updated")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hasBlePermissions = checkBlePermissions()

        setContent {
            val settings by viewModel.settings.collectAsState()
            BanditTheme(darkTheme = settings.darkMode) {
                BanditApp(
                    viewModel = viewModel,
                    hasBlePermissions = hasBlePermissions,
                    onRequestBlePermissions = {
                        blePermissionLauncher.launch(requiredBlePermissions)
                    },
                    onRequestHealthPermissions = {
                        healthPermissionLauncher.launch(viewModel.healthConnect.requiredPermissions)
                    },
                    onShareJson = { json ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_SUBJECT, "Bandit Ring Export")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        startActivity(Intent.createChooser(intent, "Export Bandit Health Data"))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasBlePermissions = checkBlePermissions()
        viewModel.refreshHealthConnectStatus()
    }

    private fun checkBlePermissions(): Boolean {
        return requiredBlePermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
