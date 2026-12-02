package me.parham1995.didban

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import me.parham1995.didban.monitor.MonitorService
import me.parham1995.didban.ui.DidbanApp
import me.parham1995.didban.ui.DidbanTheme

class MainActivity : ComponentActivity() {
    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askLocalNetwork()
        lifecycleScope.launch {
            // The monitor survives the app being closed, but not a reboot or an update.
            if ((application as DidbanApplication).settings.current().monitoring) {
                MonitorService.start(
                    this@MainActivity,
                )
            }
        }
        setContent {
            DidbanTheme {
                DidbanApp(askNotifications = ::askNotifications)
            }
        }
    }

    /** Android 17 blocks an app that targets it from the LAN and the hotspot until this is granted. */
    private fun askLocalNetwork() {
        if (Build.VERSION.SDK_INT >= 37) {
            val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                askPermissions.launch(arrayOf(permission))
            }
        }
    }

    private fun askNotifications() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            askPermissions.launch(arrayOf(permission))
        }
    }
}
