package com.aegis.shield

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.service.AlertNotifier
import com.aegis.shield.service.GuardForegroundService
import com.aegis.shield.ui.ChildScreen
import com.aegis.shield.ui.CitizenScreen
import com.aegis.shield.ui.ParentScreen
import com.aegis.shield.ui.RoleScreen
import com.aegis.shield.ui.theme.AegisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlertNotifier.ensureChannels(this)
        val shared = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme { VeroApp(shared) }
            }
        }
    }
}

@Composable
fun VeroApp(shared: String?) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var role by remember { mutableStateOf(prefs.role) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(role) {
        if (role != Role.NONE) GuardForegroundService.start(ctx)
    }

    val reset = { prefs.role = Role.NONE; role = Role.NONE }
    when (role) {
        Role.CITIZEN -> CitizenScreen(shared, reset)
        Role.PARENT -> ParentScreen(reset)
        Role.CHILD -> ChildScreen(reset)
        else -> RoleScreen { picked -> prefs.role = picked; role = picked }
    }
}
