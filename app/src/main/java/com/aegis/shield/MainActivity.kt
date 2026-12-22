package com.aegis.shield

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aegis.shield.billing.License
import com.aegis.shield.billing.MyketBilling
import com.aegis.shield.data.Bus
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.service.AlertNotifier
import com.aegis.shield.service.GuardForegroundService
import com.aegis.shield.ui.ChildScreen
import com.aegis.shield.ui.CitizenScreen
import com.aegis.shield.ui.PaywallScreen
import com.aegis.shield.ui.ParentScreen
import com.aegis.shield.ui.RoleScreen
import com.aegis.shield.ui.theme.AegisTheme

class MainActivity : ComponentActivity() {
    private val buy = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        MyketBilling.onResult(this, r.resultCode, r.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlertNotifier.ensureChannels(this)
        MyketBilling.launcher = { sender -> buy.launch(IntentSenderRequest.Builder(sender).build()) }
        val shared = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    VeroApp(shared) {
                        startActivity(Intent(this@MainActivity, HelperActivity::class.java))
                    }
                }
            }
        }
    }
}

@Composable
fun VeroApp(shared: String?, openDailyAssistant: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var role by remember { mutableStateOf(prefs.role) }
    val tick = Bus.tick
    val licensed = remember(tick) { License.active(ctx) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        MyketBilling.connect(ctx) { MyketBilling.restore(ctx) }
    }
    LaunchedEffect(role) {
        if (role != Role.NONE) {
            GuardForegroundService.start(ctx)
            com.aegis.shield.service.Watchdog.schedule(ctx)
        }
    }

    val reset = { prefs.role = Role.NONE; role = Role.NONE }
    if (role != Role.NONE && !licensed) {
        PaywallScreen()
    } else {
        Box(Modifier.fillMaxSize()) {
            when (role) {
                Role.CITIZEN -> CitizenScreen(shared, reset)
                Role.PARENT -> ParentScreen(reset)
                Role.CHILD -> ChildScreen(reset)
                else -> RoleScreen { picked -> prefs.role = picked; role = picked }
            }
            ExtendedFloatingActionButton(
                onClick = openDailyAssistant,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
                containerColor = com.aegis.shield.ui.theme.Gold,
                contentColor = com.aegis.shield.ui.theme.InkBg
            ) {
                Text("سروش ✦")
            }
        }
    }
}
