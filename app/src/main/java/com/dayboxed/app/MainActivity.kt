package com.dayboxed.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.dayboxed.app.notifications.NotificationHelper
import com.dayboxed.app.ui.DayBoxedApp
import com.dayboxed.app.ui.theme.DayBoxedTheme
import com.dayboxed.app.ui.viewmodel.DayBoxedViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: DayBoxedViewModel
    private val pendingLaunchDate = mutableStateOf<String?>(null)
    private val pendingLaunchProfileId = mutableStateOf<String?>(null)
    private val pendingOpenComposer = mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully in Settings status indicator */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#14181C")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#14181C"))
        )

        val app = application as DayBoxedApplication
        viewModel = ViewModelProvider(
            this,
            DayBoxedViewModel.Factory(app.repository, app.preferences, applicationContext)
        )[DayBoxedViewModel::class.java]

        requestNotificationPermissionIfNeeded()
        handleIntentExtras(intent)

        setContent {
            DayBoxedTheme {
                DayBoxedApp(
                    viewModel = viewModel,
                    pendingLaunchDate = pendingLaunchDate.value,
                    pendingLaunchProfileId = pendingLaunchProfileId.value,
                    pendingOpenComposer = pendingOpenComposer.value,
                    onLaunchIntentConsumed = {
                        pendingLaunchDate.value = null
                        pendingLaunchProfileId.value = null
                        pendingOpenComposer.value = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent == null) return
        val openComposer = intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_COMPOSER, false)
        val targetDate = intent.getStringExtra(NotificationHelper.EXTRA_TARGET_DATE)
        val targetProfileId = intent.getStringExtra(NotificationHelper.EXTRA_TARGET_PROFILE_ID)
        if (openComposer) {
            pendingLaunchDate.value = targetDate
            pendingLaunchProfileId.value = targetProfileId
            pendingOpenComposer.value = true
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
