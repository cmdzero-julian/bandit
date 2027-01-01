package com.cmdzero.bandit

import android.Manifest
import android.content.Intent
import androidx.health.connect.client.HealthConnectClient
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.core.view.WindowCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import com.cmdzero.bandit.health.BatteryNotifier
import com.cmdzero.bandit.ui.BanditApp
import com.cmdzero.bandit.ui.BanditViewModel
import com.cmdzero.bandit.ui.theme.BanditTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BanditViewModel by viewModels()
    private var hasBlePermissions by mutableStateOf(false)
    private var isBatteryUnrestricted by mutableStateOf(true)

    private val requiredBlePermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
        isBatteryUnrestricted = checkBatteryUnrestricted()
        if (intent?.getBooleanExtra(BatteryNotifier.EXTRA_OPEN_SLEEP_CONFIRM, false) == true) {
            viewModel.requestOpenSleepConfirm()
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val themeOverride by viewModel.themeModeOverride.collectAsState()
            val themeMode = themeOverride ?: settings.themeMode
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> systemDark
            }
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
            BanditTheme(darkTheme = useDark) {
                BanditApp(
                    viewModel = viewModel,
                    hasBlePermissions = hasBlePermissions,
                    onRequestBlePermissions = {
                        blePermissionLauncher.launch(requiredBlePermissions)
                    },
                    onRequestHealthPermissions = {
                        healthPermissionLauncher.launch(viewModel.healthConnect.requiredPermissions)
                    },
                    onOpenGoogleHealth = {
                        val ghIntent = packageManager.getLaunchIntentForPackage("com.fitbit.FitbitMobile")
                        if (ghIntent != null) {
                            startActivity(ghIntent)
                        } else {
                            val hcIntent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
                            runCatching { startActivity(hcIntent) }.onFailure {
                                viewModel.showToast("Google Health app not installed")
                            }
                        }
                    },
                    isBatteryUnrestricted = isBatteryUnrestricted,
                    onRequestBatteryUnrestricted = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                            startActivity(intent)
                        }.onFailure {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    },
                    onShareJson = { json ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_SUBJECT, "Bandit Ring Export (JSON)")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        startActivity(Intent.createChooser(intent, "Export Bandit Health Data (JSON)"))
                    },
                    onShareCsv = { csv ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Bandit History Export (CSV)")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        startActivity(Intent.createChooser(intent, "Export Bandit History (CSV)"))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BatteryNotifier.EXTRA_OPEN_SLEEP_CONFIRM, false)) {
            viewModel.requestOpenSleepConfirm()
        }
    }

    override fun onResume() {
        super.onResume()
        hasBlePermissions = checkBlePermissions()
        isBatteryUnrestricted = checkBatteryUnrestricted()
        viewModel.refreshHealthConnectStatus()
        viewModel.onAppResumed()
    }

    private fun checkBatteryUnrestricted(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun checkBlePermissions(): Boolean {
        return requiredBlePermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
